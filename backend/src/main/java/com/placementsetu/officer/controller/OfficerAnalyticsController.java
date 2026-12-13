package com.placementsetu.officer.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.officer.dto.OfficerAnalyticsResponse;
import com.placementsetu.officer.service.OfficerAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.UUID;

@Tag(name = "Officer — Academic Analytics", description = "Placement Officer academic & placement analytics dashboard and Excel export")
@RestController
@RequestMapping("/api/v1/placement-officers/analytics")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PLACEMENT_OFFICER', 'ADMIN')")
public class OfficerAnalyticsController {

    private final OfficerAnalyticsService officerAnalyticsService;

    @Operation(summary = "Get academic & placement analytics metrics and chart series")
    @GetMapping
    public ApiResponse<OfficerAnalyticsResponse> getAnalytics(
            @RequestParam(required = false) Short academicYear,
            @RequestParam(required = false) String course,
            @RequestParam(required = false) UUID companyId) {
        return ApiResponse.success(
                "Academic analytics fetched successfully",
                officerAnalyticsService.getAnalytics(academicYear, course, companyId)
        );
    }

    @Operation(summary = "Export academic & placement analytics workbook (.xlsx)")
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportAnalyticsExcel(
            @RequestParam(required = false) Short academicYear,
            @RequestParam(required = false) String course,
            @RequestParam(required = false) UUID companyId) throws IOException {
        byte[] bytes = officerAnalyticsService.exportAnalyticsExcel(academicYear, course, companyId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDispositionFormData("attachment", "PlacementSetu_Academic_Analytics.xlsx");
        headers.setContentLength(bytes.length);

        return ResponseEntity.ok()
                .headers(headers)
                .body(bytes);
    }
}
