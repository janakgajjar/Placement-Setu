package com.placementsetu.officer.service.impl;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.entity.ApplicationStatusHistory;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.application.repository.ApplicationStatusHistoryRepository;
import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.exception.ResourceNotFoundException;
import com.placementsetu.notification.entity.EmailOutbox;
import com.placementsetu.notification.repository.EmailOutboxRepository;
import com.placementsetu.notification.service.EmailOutboxDispatcher;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.officer.dto.ShortlistEmailItemDto;
import com.placementsetu.officer.dto.ShortlistEmailSummaryDto;
import com.placementsetu.officer.service.OfficerShortlistService;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.shortlist.dto.ShortlistItemDto;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.entity.ShortlistItem;
import com.placementsetu.shortlist.repository.ShortlistItemRepository;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class OfficerShortlistServiceImpl implements OfficerShortlistService {

    private static final Set<ApplicationStatus> ELIGIBLE_FOR_INVITATION = EnumSet.of(
            ApplicationStatus.APPLIED,
            ApplicationStatus.UNDER_REVIEW,
            ApplicationStatus.SHORTLISTED
    );

    private final ShortlistRepository shortlistRepository;
    private final ShortlistItemRepository shortlistItemRepository;
    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final ResumeRepository resumeRepository;
    private final EmailOutboxRepository emailOutboxRepository;
    private final EmailOutboxDispatcher emailOutboxDispatcher;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<ShortlistResponse> listShortlists(ShortlistStatus status) {
        List<Shortlist> shortlists = status != null
                ? shortlistRepository.findByStatusOrderByUpdatedAtDesc(status)
                : shortlistRepository.findByStatusNotOrderByUpdatedAtDesc(ShortlistStatus.DRAFT);

        return shortlists.stream().map(this::buildShortlistResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ShortlistResponse getShortlistDetails(UUID shortlistId) {
        Shortlist shortlist = shortlistRepository.findById(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));
        return buildShortlistResponse(shortlist);
    }

    @Override
    @Transactional
    public ShortlistResponse markUnderReview(UUID officerUserId, UUID shortlistId) {
        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        if (shortlist.getStatus() != ShortlistStatus.SUBMITTED) {
            throw new BadRequestException("Only SUBMITTED shortlists can be marked UNDER_REVIEW. Current status: " + shortlist.getStatus());
        }

        shortlist.setStatus(ShortlistStatus.UNDER_REVIEW);
        shortlist.setReviewedBy(officerUserId);
        shortlist.setReviewedAt(LocalDateTime.now());
        shortlist = shortlistRepository.save(shortlist);

        LocalDateTime now = LocalDateTime.now();
        List<ShortlistItem> items = shortlistItemRepository.findByShortlistId(shortlistId);
        for (ShortlistItem item : items) {
            applicationRepository.findById(item.getApplicationId()).ifPresent(app -> {
                if (app.getStatus() == ApplicationStatus.APPLIED) {
                    app.setStatus(ApplicationStatus.UNDER_REVIEW);
                    applicationRepository.save(app);
                    historyRepository.save(ApplicationStatusHistory.builder()
                            .applicationId(app.getId())
                            .changedByUserId(officerUserId)
                            .fromStatus(ApplicationStatus.APPLIED.name())
                            .toStatus(ApplicationStatus.UNDER_REVIEW.name())
                            .remarks("Shortlist marked under review by Placement Officer")
                            .createdAt(now)
                            .build());
                }
            });
        }

        if (auditService != null) {
            auditService.logEvent(officerUserId, "SHORTLIST_UNDER_REVIEW", "SHORTLIST", shortlist.getId(), Map.of());
        }

        return buildShortlistResponse(shortlist);
    }

    @Override
    @Transactional
    public ShortlistResponse requestRevision(UUID officerUserId, UUID shortlistId, String remarks) {
        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        ensureReviewable(shortlist);
        String trimmedRemarks = remarks != null ? remarks.trim() : "";
        if (trimmedRemarks.length() < 5) {
            throw new BadRequestException("Revision remarks must be at least 5 characters.");
        }

        shortlist.setStatus(ShortlistStatus.REVISION_REQUESTED);
        shortlist.setReviewedBy(officerUserId);
        shortlist.setReviewedAt(LocalDateTime.now());
        shortlist.setReviewRemarks(trimmedRemarks);
        shortlist = shortlistRepository.save(shortlist);

        PlacementDrive drive = driveRepository.findById(shortlist.getPlacementDriveId()).orElse(null);
        Company company = drive != null ? companyRepository.findById(drive.getCompanyId()).orElse(null) : null;

        if (auditService != null) {
            auditService.logEvent(officerUserId, "SHORTLIST_REVISION_REQUESTED", "SHORTLIST", shortlist.getId(),
                    Map.of("remarks", trimmedRemarks));
        }

        if (drive != null && company != null) {
            notificationService.notifyShortlistRevisionRequested(
                    shortlist.getId(), drive.getId(), drive.getJobTitle(),
                    company.getCompanyName(), company.getUserId(), trimmedRemarks);
        }

        return buildShortlistResponse(shortlist);
    }

    @Override
    @Transactional
    public ShortlistResponse rejectShortlist(UUID officerUserId, UUID shortlistId, String remarks) {
        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        ensureReviewable(shortlist);
        String trimmedRemarks = remarks != null ? remarks.trim() : "";
        if (trimmedRemarks.length() < 5) {
            throw new BadRequestException("Rejection remarks must be at least 5 characters.");
        }

        shortlist.setStatus(ShortlistStatus.REJECTED);
        shortlist.setReviewedBy(officerUserId);
        shortlist.setReviewedAt(LocalDateTime.now());
        shortlist.setReviewRemarks(trimmedRemarks);
        shortlist = shortlistRepository.save(shortlist);

        PlacementDrive drive = driveRepository.findById(shortlist.getPlacementDriveId()).orElse(null);
        Company company = drive != null ? companyRepository.findById(drive.getCompanyId()).orElse(null) : null;

        if (auditService != null) {
            auditService.logEvent(officerUserId, "SHORTLIST_REJECTED", "SHORTLIST", shortlist.getId(),
                    Map.of("remarks", trimmedRemarks));
        }

        if (drive != null && company != null) {
            notificationService.notifyShortlistRejected(
                    shortlist.getId(), drive.getId(), drive.getJobTitle(),
                    company.getCompanyName(), company.getUserId(), trimmedRemarks);
        }

        return buildShortlistResponse(shortlist);
    }

    @Override
    @Transactional
    public ShortlistResponse sendInterviewInvitations(UUID officerUserId, UUID shortlistId) {
        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        ensureReviewable(shortlist);

        List<ShortlistItem> items = shortlistItemRepository.findByShortlistId(shortlistId);
        if (items.isEmpty()) {
            throw new BadRequestException("Cannot send invitations: shortlist has no candidates.");
        }

        PlacementDrive drive = driveRepository.findById(shortlist.getPlacementDriveId())
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found"));
        Company company = companyRepository.findById(drive.getCompanyId())
                .orElseThrow(() -> new ResourceNotFoundException("Company not found"));

        // Phase A: Atomic pre-validation of ALL items before ANY mutation or outbox enqueue
        List<ValidatedCandidate> validatedBatch = new ArrayList<>();
        List<String> validationErrors = new ArrayList<>();

        for (ShortlistItem item : items) {
            Application app = applicationRepository.findById(item.getApplicationId()).orElse(null);
            if (app == null) {
                validationErrors.add("Application missing for shortlist item " + item.getId());
                continue;
            }
            if (!app.getPlacementDriveId().equals(shortlist.getPlacementDriveId())) {
                validationErrors.add("Application " + app.getId() + " does not belong to drive " + shortlist.getPlacementDriveId());
                continue;
            }
            if (!ELIGIBLE_FOR_INVITATION.contains(app.getStatus())) {
                validationErrors.add("Application " + app.getId() + " has invalid status " + app.getStatus()
                        + " (cannot transition to INTERVIEW_SCHEDULED)");
                continue;
            }
            StudentProfile profile = studentProfileRepository.findById(app.getStudentProfileId()).orElse(null);
            if (profile == null) {
                validationErrors.add("Student profile missing for application " + app.getId());
                continue;
            }
            User studentUser = userRepository.findById(profile.getUserId()).orElse(null);
            if (studentUser == null || studentUser.getEmail() == null || studentUser.getEmail().isBlank()) {
                validationErrors.add("Valid email missing for student " + profile.getFullName());
                continue;
            }
            validatedBatch.add(new ValidatedCandidate(app, profile, studentUser));
        }

        if (!validationErrors.isEmpty()) {
            throw new BadRequestException("Batch validation failed; no invitations were sent: " + String.join("; ", validationErrors));
        }

        // Phase B: Atomic state transition & outbox queuing (guaranteed no partial writes)
        LocalDateTime now = LocalDateTime.now();
        shortlist.setStatus(ShortlistStatus.EMAIL_SENDING);
        shortlist.setReviewedBy(officerUserId);
        shortlist.setReviewedAt(now);
        shortlist.setEmailTriggeredBy(officerUserId);
        shortlist.setEmailTriggeredAt(now);
        shortlist = shortlistRepository.save(shortlist);

        for (ValidatedCandidate candidate : validatedBatch) {
            Application app = candidate.application();
            ApplicationStatus previousStatus = app.getStatus();
            app.setStatus(ApplicationStatus.INTERVIEW_SCHEDULED);
            applicationRepository.save(app);

            historyRepository.save(ApplicationStatusHistory.builder()
                    .applicationId(app.getId())
                    .changedByUserId(officerUserId)
                    .fromStatus(previousStatus.name())
                    .toStatus(ApplicationStatus.INTERVIEW_SCHEDULED.name())
                    .remarks("Interview invitation triggered by Placement Officer")
                    .createdAt(now)
                    .build());

            notificationService.notifyInterviewInvitation(
                    shortlist.getId(),
                    app.getId(),
                    candidate.user().getId(),
                    candidate.profile().getFullName(),
                    candidate.user().getEmail(),
                    company.getCompanyName(),
                    drive.getJobTitle(),
                    shortlist.getInterviewDate(),
                    shortlist.getInterviewTime(),
                    shortlist.getInterviewVenue(),
                    shortlist.getInterviewInstructions()
            );
        }

        if (auditService != null) {
            auditService.logEvent(officerUserId, "INTERVIEW_INVITATIONS_TRIGGERED", "SHORTLIST", shortlist.getId(),
                    Map.of("driveId", drive.getId().toString(), "recipientCount", validatedBatch.size()));
        }

        return buildShortlistResponse(shortlist);
    }

    @Override
    @Transactional(readOnly = true)
    public ShortlistEmailSummaryDto getEmailStatuses(UUID shortlistId) {
        Shortlist shortlist = shortlistRepository.findById(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        return buildEmailSummary(shortlist);
    }

    @Override
    @Transactional
    public ShortlistEmailSummaryDto retryFailedEmails(UUID officerUserId, UUID shortlistId) {
        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found: " + shortlistId));

        if (shortlist.getStatus() != ShortlistStatus.EMAIL_PARTIALLY_SENT
                && shortlist.getStatus() != ShortlistStatus.EMAIL_SENDING) {
            throw new BadRequestException("Retry is only allowed for EMAIL_PARTIALLY_SENT or EMAIL_SENDING shortlists. Current status: " + shortlist.getStatus());
        }

        boolean mailReady = emailOutboxDispatcher.isMailDeliveryReady();
        List<String> targetStatuses = mailReady ? List.of("FAILED", "SKIPPED") : List.of("FAILED");

        List<EmailOutbox> toRetry = emailOutboxRepository.findByShortlistIdAndStatusIn(shortlistId, targetStatuses);
        if (toRetry.isEmpty()) {
            if (!mailReady && !emailOutboxRepository.findByShortlistIdAndStatusIn(shortlistId, List.of("SKIPPED")).isEmpty()) {
                throw new BadRequestException("Cannot retry SKIPPED emails while SMTP mail delivery is disabled or unconfigured.");
            }
            throw new BadRequestException("No failed emails found to retry for this shortlist.");
        }

        LocalDateTime now = LocalDateTime.now();
        for (EmailOutbox outbox : toRetry) {
            outbox.setStatus("PENDING");
            outbox.setAttempts(0);
            outbox.setNextRetryAt(now);
            outbox.setLastError(null);
            emailOutboxRepository.save(outbox);
        }

        shortlist.setStatus(ShortlistStatus.EMAIL_SENDING);
        shortlist = shortlistRepository.save(shortlist);

        if (auditService != null) {
            auditService.logEvent(officerUserId, "SHORTLIST_EMAILS_RETRIED", "SHORTLIST", shortlist.getId(),
                    Map.of("retriedCount", toRetry.size()));
        }

        return buildEmailSummary(shortlist);
    }

    private void ensureReviewable(Shortlist shortlist) {
        if (shortlist.getStatus() != ShortlistStatus.SUBMITTED
                && shortlist.getStatus() != ShortlistStatus.UNDER_REVIEW) {
            throw new BadRequestException("Shortlist cannot be reviewed or triggered in current status: " + shortlist.getStatus());
        }
    }

    private ShortlistResponse buildShortlistResponse(Shortlist shortlist) {
        PlacementDrive drive = driveRepository.findById(shortlist.getPlacementDriveId()).orElse(null);
        Company company = drive != null ? companyRepository.findById(drive.getCompanyId()).orElse(null) : null;
        List<ShortlistItem> items = shortlistItemRepository.findByShortlistId(shortlist.getId());
        long totalApplicants = drive != null ? applicationRepository.countByPlacementDriveId(drive.getId()) : 0;

        List<ShortlistItemDto> itemDtos = items.stream().map(item -> {
            Application app = applicationRepository.findById(item.getApplicationId()).orElse(null);
            StudentProfile profile = app != null
                    ? studentProfileRepository.findById(app.getStudentProfileId()).orElse(null)
                    : null;
            String email = profile != null
                    ? userRepository.findById(profile.getUserId()).map(User::getEmail).orElse(null)
                    : null;
            boolean hasResume = profile != null && resumeRepository.findByStudentProfileId(profile.getId()).isPresent();

            return ShortlistItemDto.builder()
                    .id(item.getId())
                    .applicationId(item.getApplicationId())
                    .studentProfileId(profile != null ? profile.getId() : null)
                    .fullName(profile != null ? profile.getFullName() : "Candidate")
                    .email(email)
                    .phone(profile != null ? profile.getPhone() : null)
                    .course(profile != null ? profile.getCourse() : null)
                    .institution(profile != null ? profile.getInstitution() : null)
                    .graduationYear(profile != null ? profile.getGraduationYear() : null)
                    .cgpa(profile != null ? profile.getCgpa() : null)
                    .backlogs(profile != null ? profile.getBacklogs() : null)
                    .applicationStatus(app != null ? app.getStatus() : null)
                    .hasResume(hasResume)
                    .addedAt(item.getCreatedAt())
                    .build();
        }).toList();

        return ShortlistResponse.builder()
                .id(shortlist.getId())
                .placementDriveId(shortlist.getPlacementDriveId())
                .jobTitle(drive != null ? drive.getJobTitle() : "Placement Drive")
                .companyName(company != null ? company.getCompanyName() : "Company")
                .status(shortlist.getStatus())
                .selectedCount(itemDtos.size())
                .totalApplicants(totalApplicants)
                .interviewDate(shortlist.getInterviewDate())
                .interviewTime(shortlist.getInterviewTime())
                .interviewVenue(shortlist.getInterviewVenue())
                .interviewInstructions(shortlist.getInterviewInstructions())
                .submittedAt(shortlist.getSubmittedAt())
                .reviewedAt(shortlist.getReviewedAt())
                .reviewRemarks(shortlist.getReviewRemarks())
                .emailTriggeredAt(shortlist.getEmailTriggeredAt())
                .items(itemDtos)
                .build();
    }

    private ShortlistEmailSummaryDto buildEmailSummary(Shortlist shortlist) {
        List<EmailOutbox> records = emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlist.getId());
        int sent = 0, pending = 0, failed = 0, skipped = 0;

        List<ShortlistEmailItemDto> itemDtos = new ArrayList<>();
        for (EmailOutbox rec : records) {
            String st = rec.getStatus();
            if ("SENT".equalsIgnoreCase(st)) sent++;
            else if ("PENDING".equalsIgnoreCase(st)) pending++;
            else if ("FAILED".equalsIgnoreCase(st)) failed++;
            else if ("SKIPPED".equalsIgnoreCase(st)) skipped++;

            String studentName = rec.getRecipientUserId() != null
                    ? studentProfileRepository.findByUserId(rec.getRecipientUserId())
                            .map(StudentProfile::getFullName)
                            .orElse(rec.getRecipientEmail())
                    : rec.getRecipientEmail();

            itemDtos.add(ShortlistEmailItemDto.builder()
                    .outboxId(rec.getId())
                    .applicationId(rec.getApplicationId())
                    .studentName(studentName)
                    .recipientEmail(rec.getRecipientEmail())
                    .status(rec.getStatus())
                    .attempts(rec.getAttempts())
                    .maxAttempts(rec.getMaxAttempts())
                    .sentAt(rec.getSentAt())
                    .nextRetryAt(rec.getNextRetryAt())
                    .lastError(rec.getLastError())
                    .build());
        }

        return ShortlistEmailSummaryDto.builder()
                .shortlistId(shortlist.getId())
                .shortlistStatus(shortlist.getStatus())
                .totalEmails(records.size())
                .sentCount(sent)
                .pendingCount(pending)
                .failedCount(failed)
                .skippedCount(skipped)
                .mailDeliveryReady(emailOutboxDispatcher.isMailDeliveryReady())
                .items(itemDtos)
                .build();
    }

    private record ValidatedCandidate(Application application, StudentProfile profile, User user) {}
}
