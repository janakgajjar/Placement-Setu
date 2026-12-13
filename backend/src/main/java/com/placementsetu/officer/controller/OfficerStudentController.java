package com.placementsetu.officer.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.officer.dto.ProfileChangesRequest;
import com.placementsetu.officer.service.OfficerStudentService;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.security.CustomUserDetails;
import com.placementsetu.student.dto.StudentProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Officer — Student Profiles", description = "Placement Officer review and approval of student profiles")
@RestController
@RequestMapping("/api/v1/placement-officers/students")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PLACEMENT_OFFICER', 'ADMIN')")
public class OfficerStudentController {

    private final OfficerStudentService officerStudentService;

    @Operation(summary = "List student profiles filtered by approval status, lock status, and search query")
    @GetMapping
    public ApiResponse<Page<StudentProfileResponse>> getStudentProfiles(
            @RequestParam(required = false) ProfileApprovalStatus status,
            @RequestParam(required = false) Boolean lockedOnly,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20) Pageable pageable) {
        ProfileApprovalStatus effectiveStatus = (status == null && !Boolean.TRUE.equals(lockedOnly))
                ? ProfileApprovalStatus.SUBMITTED
                : status;
        return ApiResponse.success("Student profiles fetched successfully",
                officerStudentService.getStudentProfiles(effectiveStatus, lockedOnly, search, pageable));
    }

    @Operation(summary = "Approve a submitted student profile")
    @PostMapping("/{profileId}/approve")
    public ApiResponse<StudentProfileResponse> approveStudentProfile(
            @PathVariable UUID profileId,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ApiResponse.success("Student profile approved successfully",
                officerStudentService.approveStudentProfile(principal.getId(), profileId));
    }

    @Operation(summary = "Request changes on a submitted student profile")
    @PostMapping("/{profileId}/request-changes")
    public ApiResponse<StudentProfileResponse> requestProfileChanges(
            @PathVariable UUID profileId,
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ProfileChangesRequest request) {
        return ApiResponse.success("Changes requested on student profile",
                officerStudentService.requestProfileChanges(principal.getId(), profileId, request.getRemarks()));
    }

    @Operation(summary = "Unlock a temporarily locked student account immediately")
    @PostMapping("/{profileId}/unlock")
    public ApiResponse<StudentProfileResponse> unlockStudentAccount(
            @PathVariable UUID profileId,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ApiResponse.success("Student account unlocked successfully",
                officerStudentService.unlockStudentAccount(principal.getId(), profileId));
    }

    @Operation(summary = "Securely view or download a student's resume during KYC review")
    @GetMapping("/{profileId}/resume")
    public ResponseEntity<Resource> viewStudentResume(@PathVariable UUID profileId) {
        ResumeService.ResumeDownloadPayload payload = officerStudentService.loadStudentResume(profileId);
        String fileName = payload.fileName() != null
                ? payload.fileName().replaceAll("[^a-zA-Z0-9._-]", "_")
                : "resume.pdf";
        MediaType mediaType;
        try {
            mediaType = payload.contentType() != null
                    ? MediaType.parseMediaType(payload.contentType())
                    : MediaType.APPLICATION_OCTET_STREAM;
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileName + "\"")
                .body(payload.resource());
    }
}
