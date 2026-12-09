package com.placementsetu.officer.service;

import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.student.dto.StudentProfileResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface OfficerStudentService {

    Page<StudentProfileResponse> getStudentProfiles(ProfileApprovalStatus status, Pageable pageable);

    Page<StudentProfileResponse> getStudentProfiles(ProfileApprovalStatus status, Boolean lockedOnly, String search, Pageable pageable);

    StudentProfileResponse approveStudentProfile(UUID officerUserId, UUID profileId);

    StudentProfileResponse requestProfileChanges(UUID officerUserId, UUID profileId, String remarks);

    StudentProfileResponse unlockStudentAccount(UUID officerUserId, UUID profileId);

    ResumeService.ResumeDownloadPayload loadStudentResume(UUID profileId);
}
