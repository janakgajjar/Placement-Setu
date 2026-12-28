package com.placementsetu.shortlist.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.security.CustomUserDetails;
import com.placementsetu.shortlist.dto.AddShortlistItemRequest;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.dto.SubmitShortlistRequest;
import com.placementsetu.shortlist.service.ShortlistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Company Shortlist", description = "Company shortlist selection and submission APIs for closed placement drives")
@RestController
@RequestMapping("/api/v1/companies/me")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COMPANY')")
public class CompanyShortlistController {

    private final ShortlistService shortlistService;

    @Operation(summary = "List all shortlists owned by the company with optional status filter")
    @GetMapping("/shortlists")
    public ApiResponse<List<ShortlistResponse>> listCompanyShortlists(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(required = false) ShortlistStatus status) {
        return ApiResponse.success("Company shortlists fetched successfully",
                shortlistService.listCompanyShortlists(principal.getId(), status));
    }

    @Operation(summary = "Get or initialize draft shortlist for a closed placement drive")
    @GetMapping("/drives/{driveId}/shortlist")
    public ApiResponse<ShortlistResponse> getShortlist(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID driveId) {
        return ApiResponse.success("Shortlist fetched successfully",
                shortlistService.getShortlist(principal.getId(), driveId));
    }

    @Operation(summary = "Add a drive applicant to the shortlist")
    @PostMapping("/drives/{driveId}/shortlist/items")
    public ApiResponse<ShortlistResponse> addCandidate(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID driveId,
            @Valid @RequestBody AddShortlistItemRequest request) {
        return ApiResponse.success("Candidate added to shortlist",
                shortlistService.addCandidate(principal.getId(), driveId, request.getApplicationId()));
    }

    @Operation(summary = "Remove a candidate from the draft shortlist")
    @DeleteMapping("/drives/{driveId}/shortlist/items/{applicationId}")
    public ApiResponse<ShortlistResponse> removeCandidate(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID driveId,
            @PathVariable UUID applicationId) {
        return ApiResponse.success("Candidate removed from shortlist",
                shortlistService.removeCandidate(principal.getId(), driveId, applicationId));
    }

    @Operation(summary = "Submit shortlist with interview details to Placement Officer")
    @PostMapping("/drives/{driveId}/shortlist/submit")
    public ApiResponse<ShortlistResponse> submitShortlist(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID driveId,
            @Valid @RequestBody SubmitShortlistRequest request) {
        return ApiResponse.success("Shortlist submitted to Placement Officer successfully",
                shortlistService.submitShortlist(principal.getId(), driveId, request));
    }
}
