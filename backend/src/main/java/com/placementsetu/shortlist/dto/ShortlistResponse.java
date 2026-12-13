package com.placementsetu.shortlist.dto;

import com.placementsetu.common.enums.ShortlistStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShortlistResponse {
    private UUID id;
    private UUID placementDriveId;
    private String jobTitle;
    private String companyName;
    private ShortlistStatus status;
    private int selectedCount;
    private long totalApplicants;
    private LocalDate interviewDate;
    private String interviewTime;
    private String interviewVenue;
    private String interviewInstructions;
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    private String reviewRemarks;
    private LocalDateTime emailTriggeredAt;
    private List<ShortlistItemDto> items;
}
