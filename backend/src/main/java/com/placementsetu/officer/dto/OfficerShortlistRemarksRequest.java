package com.placementsetu.officer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OfficerShortlistRemarksRequest {

    @NotBlank(message = "Remarks are required")
    @Size(min = 5, max = 1000, message = "Remarks must be between 5 and 1000 characters")
    private String remarks;
}
