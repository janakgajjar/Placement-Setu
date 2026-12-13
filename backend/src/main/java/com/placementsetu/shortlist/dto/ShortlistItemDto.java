package com.placementsetu.shortlist.dto;

import com.placementsetu.common.enums.ApplicationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShortlistItemDto {
    private UUID id;
    private UUID applicationId;
    private UUID studentProfileId;
    private String fullName;
    private String email;
    private String phone;
    private String course;
    private String institution;
    private Short graduationYear;
    private BigDecimal cgpa;
    private Integer backlogs;
    private ApplicationStatus applicationStatus;
    private boolean hasResume;
    private LocalDateTime addedAt;
}
