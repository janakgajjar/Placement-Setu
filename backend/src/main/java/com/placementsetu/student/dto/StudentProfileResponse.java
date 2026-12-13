package com.placementsetu.student.dto;

import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.common.enums.ProfileStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StudentProfileResponse {
    private UUID id;
    private String apparId;
    private String fullName;
    private String email;
    private String phone;
    private String gender;
    private LocalDate dateOfBirth;
    private String course;
    private String institution;
    private Short graduationYear;
    private BigDecimal cgpa;
    private Integer backlogs;
    private String address;
    private String linkedinUrl;
    private String githubUrl;
    private ProfileStatus profileStatus;
    private ProfileApprovalStatus approvalStatus;
    private String reviewRemarks;
    private UUID reviewedBy;
    private LocalDateTime reviewedAt;
    private boolean placementLocked;
    private List<String> skills;
    private List<ProjectResponse> projects;
    private List<CertificationResponse> certifications;
    private boolean resumeUploaded;
    private String resumeProcessingStatus;
    private List<String> missingFields;
    private int completionPercentage;
    private boolean accountLocked;
    private LocalDateTime lockedAt;
    private LocalDateTime lockoutUntil;
    private int failedAttemptCount;
}
