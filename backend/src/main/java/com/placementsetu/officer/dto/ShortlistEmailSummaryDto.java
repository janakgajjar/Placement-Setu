package com.placementsetu.officer.dto;

import com.placementsetu.common.enums.ShortlistStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShortlistEmailSummaryDto {
    private UUID shortlistId;
    private ShortlistStatus shortlistStatus;
    private int totalEmails;
    private int sentCount;
    private int pendingCount;
    private int failedCount;
    private int skippedCount;
    private boolean mailDeliveryReady;
    private List<ShortlistEmailItemDto> items;
}
