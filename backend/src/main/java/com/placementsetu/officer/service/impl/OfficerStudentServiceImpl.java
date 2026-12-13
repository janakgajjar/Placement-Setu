package com.placementsetu.officer.service.impl;

import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.NotificationType;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.common.enums.UserRole;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.exception.ResourceNotFoundException;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.officer.service.OfficerStudentService;
import com.placementsetu.resume.entity.Resume;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.resume.storage.ResumeStorageService;
import com.placementsetu.student.dto.StudentProfileResponse;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.student.service.StudentProfileService;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OfficerStudentServiceImpl implements OfficerStudentService {

    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final StudentProfileService studentProfileService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ResumeRepository resumeRepository;
    private final ResumeStorageService resumeStorageService;

    @Autowired
    public OfficerStudentServiceImpl(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            StudentProfileService studentProfileService,
            NotificationService notificationService,
            AuditService auditService,
            ResumeRepository resumeRepository,
            ResumeStorageService resumeStorageService) {
        this.studentProfileRepository = studentProfileRepository;
        this.userRepository = userRepository;
        this.studentProfileService = studentProfileService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.resumeRepository = resumeRepository;
        this.resumeStorageService = resumeStorageService;
    }

    public OfficerStudentServiceImpl(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            StudentProfileService studentProfileService,
            NotificationService notificationService,
            AuditService auditService) {
        this(studentProfileRepository, userRepository, studentProfileService, notificationService, auditService, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StudentProfileResponse> getStudentProfiles(ProfileApprovalStatus status, Pageable pageable) {
        ProfileApprovalStatus filter = status != null ? status : ProfileApprovalStatus.SUBMITTED;
        return getStudentProfiles(filter, false, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StudentProfileResponse> getStudentProfiles(
            ProfileApprovalStatus status,
            Boolean lockedOnly,
            String search,
            Pageable pageable) {
        boolean onlyLocked = Boolean.TRUE.equals(lockedOnly);
        String trimmedSearch = (search != null && !search.isBlank()) ? search.trim().toLowerCase() : null;

        if (!onlyLocked && trimmedSearch == null && status != null) {
            return studentProfileRepository.findByApprovalStatus(status, pageable)
                    .map(profile -> enrichWithUser(profile, userRepository.findById(profile.getUserId()).orElse(null)));
        }

        List<StudentProfile> candidates = studentProfileRepository.findAll();
        Map<UUID, User> usersById = userRepository.findAllById(
                        candidates.stream().map(StudentProfile::getUserId).distinct().toList()
                ).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        LocalDateTime now = LocalDateTime.now();
        List<StudentProfileResponse> filtered = candidates.stream()
                .filter(p -> status == null || p.getApprovalStatus() == status)
                .filter(p -> {
                    User u = usersById.get(p.getUserId());
                    if (onlyLocked) {
                        return u != null && u.isLockedOut(now);
                    }
                    return true;
                })
                .filter(p -> {
                    if (trimmedSearch == null) return true;
                    User u = usersById.get(p.getUserId());
                    String email = u != null && u.getEmail() != null ? u.getEmail().toLowerCase() : "";
                    String name = p.getFullName() != null ? p.getFullName().toLowerCase() : "";
                    String appar = p.getApparId() != null ? p.getApparId().toLowerCase() : "";
                    String course = p.getCourse() != null ? p.getCourse().toLowerCase() : "";
                    return name.contains(trimmedSearch) || email.contains(trimmedSearch)
                            || appar.contains(trimmedSearch) || course.contains(trimmedSearch);
                })
                .map(p -> enrichWithUser(p, usersById.get(p.getUserId())))
                .toList();

        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), filtered.size());
        List<StudentProfileResponse> pageContent = start >= filtered.size() ? List.of() : filtered.subList(start, end);
        return new PageImpl<>(pageContent, pageable, filtered.size());
    }

    @Override
    @Transactional
    public StudentProfileResponse unlockStudentAccount(UUID officerUserId, UUID profileId) {
        StudentProfile profile = studentProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found: " + profileId));

        User user = userRepository.findById(profile.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User account not found for student profile: " + profileId));

        if (user.getRole() != UserRole.STUDENT) {
            throw new BadRequestException("Only student accounts can be unlocked through this endpoint.");
        }

        user.unlockByOfficer(officerUserId, LocalDateTime.now());
        user = userRepository.save(user);

        if (auditService != null) {
            auditService.logEvent(officerUserId, "ACCOUNT_UNLOCKED", "USER", user.getId(),
                    Map.of("studentProfileId", profile.getId().toString(), "email", user.getEmail()));
        }

        return enrichWithUser(profile, user);
    }

    @Override
    @Transactional(readOnly = true)
    public ResumeService.ResumeDownloadPayload loadStudentResume(UUID profileId) {
        studentProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found: " + profileId));
        Resume resume = resumeRepository.findByStudentProfileId(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("No resume uploaded by this student."));
        org.springframework.core.io.Resource resource = resumeStorageService.loadAsResource(resume.getStorageKey());
        return new ResumeService.ResumeDownloadPayload(resource, resume.getFileName(), resume.getFileType());
    }

    private StudentProfileResponse enrichWithUser(StudentProfile profile, User user) {
        String email = user != null ? user.getEmail() : null;
        StudentProfileResponse base = studentProfileService.toResponse(profile, email);
        if (user == null) {
            return base;
        }
        return base.toBuilder()
                .accountLocked(user.isLockedOut())
                .lockedAt(user.getLockedAt())
                .lockoutUntil(user.getLockoutUntil())
                .failedAttemptCount(user.getFailedAttemptCount())
                .build();
    }

    @Override
    @Transactional
    public StudentProfileResponse approveStudentProfile(UUID officerUserId, UUID profileId) {
        StudentProfile profile = studentProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found: " + profileId));

        if (profile.getApprovalStatus() != ProfileApprovalStatus.SUBMITTED) {
            throw new BadRequestException("Only profiles in SUBMITTED status can be approved. Current status: " + profile.getApprovalStatus());
        }

        profile.setApprovalStatus(ProfileApprovalStatus.APPROVED);
        profile.setReviewedBy(officerUserId);
        profile.setReviewedAt(LocalDateTime.now());
        profile.setReviewRemarks(null);
        profile = studentProfileRepository.save(profile);

        if (auditService != null) {
            auditService.logEvent(officerUserId, "PROFILE_APPROVED", "STUDENT_PROFILE", profile.getId(),
                    java.util.Map.of("studentUserId", profile.getUserId().toString()));
        }

        notificationService.notifyUser(
                profile.getUserId(),
                NotificationType.PROFILE_APPROVED,
                "Student Profile Approved",
                "Your student placement profile has been approved by the Placement Officer.",
                "STUDENT_PROFILE",
                profile.getId(),
                "PROFILE_APPROVED:" + profile.getId() + ":" + System.currentTimeMillis()
        );

        String email = userRepository.findById(profile.getUserId()).map(User::getEmail).orElse(null);
        return studentProfileService.toResponse(profile, email);
    }

    @Override
    @Transactional
    public StudentProfileResponse requestProfileChanges(UUID officerUserId, UUID profileId, String remarks) {
        if (remarks == null || remarks.trim().length() < 5) {
            throw new BadRequestException("Review remarks must be at least 5 characters.");
        }

        StudentProfile profile = studentProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found: " + profileId));

        if (profile.getApprovalStatus() != ProfileApprovalStatus.SUBMITTED) {
            throw new BadRequestException("Changes can only be requested for profiles in SUBMITTED status. Current status: " + profile.getApprovalStatus());
        }

        String trimmedRemarks = remarks.trim();
        profile.setApprovalStatus(ProfileApprovalStatus.CHANGES_REQUESTED);
        profile.setReviewedBy(officerUserId);
        profile.setReviewedAt(LocalDateTime.now());
        profile.setReviewRemarks(trimmedRemarks);
        profile = studentProfileRepository.save(profile);

        if (auditService != null) {
            auditService.logEvent(officerUserId, "PROFILE_CHANGES_REQUESTED", "STUDENT_PROFILE", profile.getId(),
                    java.util.Map.of("studentUserId", profile.getUserId().toString()));
        }

        if (auditService != null) {
            auditService.logEvent(officerUserId, "PROFILE_APPROVED", "STUDENT_PROFILE", profile.getId(),
                    java.util.Map.of("studentUserId", profile.getUserId().toString()));
        }

        notificationService.notifyUser(
                profile.getUserId(),
                NotificationType.PROFILE_CHANGES_REQUESTED,
                "Changes Requested on Student Profile",
                "The Placement Officer requested changes to your profile: " + trimmedRemarks,
                "STUDENT_PROFILE",
                profile.getId(),
                "PROFILE_CHANGES_REQUESTED:" + profile.getId() + ":" + System.currentTimeMillis()
        );

        String email = userRepository.findById(profile.getUserId()).map(User::getEmail).orElse(null);
        return studentProfileService.toResponse(profile, email);
    }
}
