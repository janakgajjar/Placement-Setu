package com.placementsetu.shortlist.service.impl;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.exception.ResourceNotFoundException;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.shortlist.dto.ShortlistItemDto;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.dto.SubmitShortlistRequest;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.entity.ShortlistItem;
import com.placementsetu.shortlist.repository.ShortlistItemRepository;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import com.placementsetu.shortlist.service.ShortlistService;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShortlistServiceImpl implements ShortlistService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final ShortlistRepository shortlistRepository;
    private final ShortlistItemRepository shortlistItemRepository;
    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final ApplicationRepository applicationRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final ResumeRepository resumeRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<ShortlistResponse> listCompanyShortlists(UUID companyUserId, ShortlistStatus status) {
        Company company = resolveCompany(companyUserId);
        List<PlacementDrive> companyDrives = driveRepository.findByCompanyId(company.getId());
        List<ShortlistResponse> results = new java.util.ArrayList<>();
        for (PlacementDrive drive : companyDrives) {
            shortlistRepository.findByPlacementDriveId(drive.getId()).ifPresent(sl -> {
                if (status == null || sl.getStatus() == status) {
                    results.add(buildResponse(sl, drive, company));
                }
            });
        }
        results.sort((a, b) -> {
            LocalDateTime ta = a.getReviewedAt() != null ? a.getReviewedAt() : a.getSubmittedAt();
            LocalDateTime tb = b.getReviewedAt() != null ? b.getReviewedAt() : b.getSubmittedAt();
            if (ta == null && tb == null) return 0;
            if (ta == null) return 1;
            if (tb == null) return -1;
            return tb.compareTo(ta);
        });
        return results;
    }

    @Override
    @Transactional
    public ShortlistResponse getShortlist(UUID companyUserId, UUID driveId) {
        Company company = resolveCompany(companyUserId);
        PlacementDrive drive = requireOwnedClosedDrive(company, driveId);

        Shortlist shortlist = shortlistRepository.findByPlacementDriveId(driveId)
                .orElseGet(() -> shortlistRepository.save(Shortlist.builder()
                        .placementDriveId(driveId)
                        .status(ShortlistStatus.DRAFT)
                        .build()));

        return buildResponse(shortlist, drive, company);
    }

    @Override
    @Transactional
    public ShortlistResponse addCandidate(UUID companyUserId, UUID driveId, UUID applicationId) {
        Company company = resolveCompany(companyUserId);
        PlacementDrive drive = requireOwnedClosedDrive(company, driveId);

        Shortlist shortlist = shortlistRepository.findByPlacementDriveId(driveId)
                .orElseGet(() -> shortlistRepository.save(Shortlist.builder()
                        .placementDriveId(driveId)
                        .status(ShortlistStatus.DRAFT)
                        .build()));

        ensureEditableByCompany(shortlist);

        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + applicationId));

        if (!application.getPlacementDriveId().equals(driveId)) {
            throw new BadRequestException("Application does not belong to this placement drive.");
        }

        ApplicationStatus appStatus = application.getStatus();
        if (appStatus == ApplicationStatus.WITHDRAWN
                || appStatus == ApplicationStatus.REJECTED
                || appStatus == ApplicationStatus.SELECTED) {
            throw new BadRequestException("Cannot shortlist application with status: " + appStatus);
        }

        if (shortlistItemRepository.existsByShortlistIdAndApplicationId(shortlist.getId(), applicationId)) {
            throw new BadRequestException("Candidate is already in the shortlist for this drive.");
        }

        ShortlistItem item = ShortlistItem.builder()
                .shortlistId(shortlist.getId())
                .applicationId(applicationId)
                .placementDriveId(driveId)
                .build();
        shortlistItemRepository.save(item);

        if (auditService != null) {
            auditService.logEvent(companyUserId, "SHORTLIST_ITEM_ADDED", "SHORTLIST", shortlist.getId(),
                    Map.of("applicationId", applicationId.toString(), "driveId", driveId.toString()));
        }

        return buildResponse(shortlist, drive, company);
    }

    @Override
    @Transactional
    public ShortlistResponse removeCandidate(UUID companyUserId, UUID driveId, UUID applicationId) {
        Company company = resolveCompany(companyUserId);
        PlacementDrive drive = requireOwnedClosedDrive(company, driveId);

        Shortlist shortlist = shortlistRepository.findByPlacementDriveId(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Shortlist not found for drive: " + driveId));

        ensureEditableByCompany(shortlist);

        if (!shortlistItemRepository.existsByShortlistIdAndApplicationId(shortlist.getId(), applicationId)) {
            throw new ResourceNotFoundException("Candidate is not in this shortlist.");
        }

        shortlistItemRepository.deleteByShortlistIdAndApplicationId(shortlist.getId(), applicationId);

        if (auditService != null) {
            auditService.logEvent(companyUserId, "SHORTLIST_ITEM_REMOVED", "SHORTLIST", shortlist.getId(),
                    Map.of("applicationId", applicationId.toString(), "driveId", driveId.toString()));
        }

        return buildResponse(shortlist, drive, company);
    }

    @Override
    @Transactional
    public ShortlistResponse submitShortlist(UUID companyUserId, UUID driveId, SubmitShortlistRequest request) {
        Company company = resolveCompany(companyUserId);
        PlacementDrive drive = requireOwnedClosedDrive(company, driveId);

        Shortlist shortlist = shortlistRepository.findByPlacementDriveId(driveId)
                .orElseThrow(() -> new BadRequestException("Please shortlist at least one candidate before submitting."));

        ensureEditableByCompany(shortlist);

        long itemCount = shortlistItemRepository.countByShortlistId(shortlist.getId());
        if (itemCount == 0) {
            throw new BadRequestException("At least one candidate must be shortlisted before submission.");
        }

        LocalDate todayIst = LocalDate.now(IST_ZONE);
        if (request.getInterviewDate() == null || !request.getInterviewDate().isAfter(todayIst)) {
            throw new BadRequestException("Interview date must be a future date (IST).");
        }

        String timeTrimmed = request.getInterviewTime() != null ? request.getInterviewTime().trim() : "";
        if (timeTrimmed.isEmpty()) {
            throw new BadRequestException("Interview time is required.");
        }

        String venueTrimmed = request.getInterviewVenue() != null ? request.getInterviewVenue().trim() : "";
        if (venueTrimmed.isEmpty()) {
            throw new BadRequestException("Interview venue cannot be blank.");
        }

        shortlist.setInterviewDate(request.getInterviewDate());
        shortlist.setInterviewTime(timeTrimmed);
        shortlist.setInterviewVenue(venueTrimmed);
        shortlist.setInterviewInstructions(
                request.getInterviewInstructions() != null && !request.getInterviewInstructions().isBlank()
                        ? request.getInterviewInstructions().trim()
                        : null);
        shortlist.setStatus(ShortlistStatus.SUBMITTED);
        shortlist.setSubmittedAt(LocalDateTime.now());
        shortlist.setSubmittedBy(companyUserId);
        shortlist = shortlistRepository.save(shortlist);

        if (auditService != null) {
            auditService.logEvent(companyUserId, "SHORTLIST_SUBMITTED", "SHORTLIST", shortlist.getId(),
                    Map.of("driveId", driveId.toString(), "candidateCount", itemCount));
        }

        notificationService.notifyShortlistSubmitted(
                shortlist.getId(), driveId, drive.getJobTitle(), company.getCompanyName(), (int) itemCount);

        return buildResponse(shortlist, drive, company);
    }

    private Company resolveCompany(UUID companyUserId) {
        return companyRepository.findByUserId(companyUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found for user"));
    }

    private PlacementDrive requireOwnedClosedDrive(Company company, UUID driveId) {
        PlacementDrive drive = driveRepository.findById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found: " + driveId));

        if (!drive.getCompanyId().equals(company.getId()) && !drive.getCompanyId().equals(company.getUserId())) {
            throw new AccessDeniedException("You do not have permission to manage the shortlist for this drive.");
        }

        if (drive.getStatus() != DriveStatus.CLOSED
                && (drive.getRegistrationEnd() == null || LocalDateTime.now().isBefore(drive.getRegistrationEnd()))) {
            throw new BadRequestException("Shortlisting is only permitted after the placement drive closes or its registration deadline passes.");
        }

        return drive;
    }

    private void ensureEditableByCompany(Shortlist shortlist) {
        if (shortlist.getStatus() != ShortlistStatus.DRAFT
                && shortlist.getStatus() != ShortlistStatus.REVISION_REQUESTED) {
            throw new BadRequestException("Shortlist cannot be modified in current status: " + shortlist.getStatus());
        }
    }

    private ShortlistResponse buildResponse(Shortlist shortlist, PlacementDrive drive, Company company) {
        List<ShortlistItem> items = shortlistItemRepository.findByShortlistId(shortlist.getId());
        long totalApplicants = applicationRepository.countByPlacementDriveId(drive.getId());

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
                .jobTitle(drive.getJobTitle())
                .companyName(company.getCompanyName())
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
}
