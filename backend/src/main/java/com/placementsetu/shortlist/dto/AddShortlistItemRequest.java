package com.placementsetu.shortlist.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AddShortlistItemRequest {

    @NotNull(message = "Application ID is required")
    private UUID applicationId;
}
