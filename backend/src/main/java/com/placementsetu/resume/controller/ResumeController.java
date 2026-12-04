package com.placementsetu.resume.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.resume.dto.ResumeResponseDto;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Resume", description = "Student resume upload and background async processing")
@RestController
@RequestMapping("/api/v1/resumes")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resumeService;

    // ─────────────────────────────────────────────────────────────────────────
    // Student Single Resume Operations
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(summary = "Upload and parse resume synchronously")
    @PostMapping(value = "/me", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<ResumeResponseDto> upload(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam("file") MultipartFile file) throws Exception {
        return ApiResponse.success("Resume uploaded and processed successfully",
                resumeService.uploadAndParse(principal.getId(), file));
    }

    @Operation(summary = "Upload resume asynchronously in background (Non-blocking with notifications)")
    @PostMapping(value = "/me/async", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<ResumeResponseDto> uploadAsync(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam("file") MultipartFile file) throws Exception {
        return ApiResponse.success("Resume accepted for background AI processing. You will receive an in-app and email notification upon completion.",
                resumeService.uploadAndParseAsync(principal.getId(), file));
    }

    @Operation(summary = "Get current student's resume metadata and parsed status")
    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ApiResponse<ResumeResponseDto> getMine(@AuthenticationPrincipal CustomUserDetails principal) {
        return ApiResponse.success("Resume fetched successfully", resumeService.getMine(principal.getId()));
    }

    @Operation(summary = "Download applicant resume for an owned drive (Company, Placement Officer, or Admin)")
    @GetMapping("/application/{applicationId}/download")
    @PreAuthorize("hasAnyRole('COMPANY', 'PLACEMENT_OFFICER', 'ADMIN')")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> downloadForApplication(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable java.util.UUID applicationId) {
        ResumeService.ResumeDownloadPayload payload = resumeService.loadResumeForApplication(principal.getId(), applicationId);
        String fileName = payload.fileName() != null ? payload.fileName().replaceAll("[^a-zA-Z0-9._-]", "_") : "resume.pdf";
        org.springframework.http.MediaType mediaType;
        try {
            mediaType = payload.contentType() != null
                    ? org.springframework.http.MediaType.parseMediaType(payload.contentType())
                    : org.springframework.http.MediaType.APPLICATION_OCTET_STREAM;
        } catch (Exception e) {
            mediaType = org.springframework.http.MediaType.APPLICATION_OCTET_STREAM;
        }
        return org.springframework.http.ResponseEntity.ok()
                .contentType(mediaType)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(payload.resource());
    }
}
