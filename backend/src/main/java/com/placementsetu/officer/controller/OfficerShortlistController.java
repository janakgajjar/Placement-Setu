package com.placementsetu.officer.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.officer.dto.OfficerShortlistRemarksRequest;
import com.placementsetu.officer.dto.ShortlistEmailSummaryDto;
import com.placementsetu.officer.service.OfficerShortlistService;
import com.placementsetu.security.CustomUserDetails;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Officer — Shortlists", description = "Placement Officer shortlist review, interview invitation trigger, and email delivery tracking")
@RestController
@RequestMapping("/api/v1/placement-officers/shortlists")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PLACEMENT_OFFICER', 'ADMIN')")
public class OfficerShortlistController {

    private final OfficerShortlistService officerShortlistService;

    @Operation(summary = "List submitted shortlists with optional status filter")
    @GetMapping
    public ApiResponse<List<ShortlistResponse>> listShortlists(
            @RequestParam(required = false) ShortlistStatus status) {
        return ApiResponse.success("Shortlists fetched successfully",
                officerShortlistService.listShortlists(status));
    }

    @Operation(summary = "View full shortlist submission details including candidates and interview info")
    @GetMapping("/{shortlistId}")
    public ApiResponse<ShortlistResponse> getShortlistDetails(@PathVariable UUID shortlistId) {
        return ApiResponse.success("Shortlist details fetched successfully",
                officerShortlistService.getShortlistDetails(shortlistId));
    }

    @Operation(summary = "Mark a SUBMITTED shortlist as UNDER_REVIEW")
    @PostMapping("/{shortlistId}/under-review")
    public ApiResponse<ShortlistResponse> markUnderReview(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shortlistId) {
        return ApiResponse.success("Shortlist marked as under review",
                officerShortlistService.markUnderReview(principal.getId(), shortlistId));
    }

    @Operation(summary = "Request revisions on a submitted shortlist")
    @PostMapping("/{shortlistId}/request-revision")
    public ApiResponse<ShortlistResponse> requestRevision(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shortlistId,
            @Valid @RequestBody OfficerShortlistRemarksRequest request) {
        return ApiResponse.success("Revision requested on shortlist",
                officerShortlistService.requestRevision(principal.getId(), shortlistId, request.getRemarks()));
    }

    @Operation(summary = "Reject a submitted shortlist")
    @PostMapping("/{shortlistId}/reject")
    public ApiResponse<ShortlistResponse> rejectShortlist(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shortlistId,
            @Valid @RequestBody OfficerShortlistRemarksRequest request) {
        return ApiResponse.success("Shortlist rejected",
                officerShortlistService.rejectShortlist(principal.getId(), shortlistId, request.getRemarks()));
    }

    @Operation(summary = "Trigger individual interview invitation emails for all shortlisted candidates")
    @PostMapping("/{shortlistId}/send-invitations")
    public ApiResponse<ShortlistResponse> sendInterviewInvitations(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shortlistId) {
        return ApiResponse.success("Interview invitations queued for delivery",
                officerShortlistService.sendInterviewInvitations(principal.getId(), shortlistId));
    }

    @Operation(summary = "Get per-student email delivery statuses for a shortlist")
    @GetMapping("/{shortlistId}/email-status")
    public ApiResponse<ShortlistEmailSummaryDto> getEmailStatuses(@PathVariable UUID shortlistId) {
        return ApiResponse.success("Email delivery statuses fetched successfully",
                officerShortlistService.getEmailStatuses(shortlistId));
    }

    @Operation(summary = "Retry failed or skipped interview invitation emails for a shortlist")
    @PostMapping("/{shortlistId}/retry-failed-emails")
    public ApiResponse<ShortlistEmailSummaryDto> retryFailedEmails(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shortlistId) {
        return ApiResponse.success("Failed invitations re-queued for delivery",
                officerShortlistService.retryFailedEmails(principal.getId(), shortlistId));
    }
}
