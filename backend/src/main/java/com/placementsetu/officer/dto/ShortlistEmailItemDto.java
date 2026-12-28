package com.placementsetu.officer.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShortlistEmailItemDto {
    private UUID outboxId;
    private UUID applicationId;
    private String studentName;
    private String recipientEmail;
    private String status;
    private int attempts;
    private int maxAttempts;
    private LocalDateTime sentAt;
    private LocalDateTime nextRetryAt;
    private String lastError;
}
