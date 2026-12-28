package com.placementsetu.shortlist.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SubmitShortlistRequest {

    @NotNull(message = "Interview date is required")
    private LocalDate interviewDate;

    @NotBlank(message = "Interview time is required")
    @Size(max = 50, message = "Interview time must not exceed 50 characters")
    private String interviewTime;

    @NotBlank(message = "Interview venue is required")
    @Size(max = 255, message = "Interview venue must not exceed 255 characters")
    private String interviewVenue;

    @Size(max = 2000, message = "Interview instructions must not exceed 2000 characters")
    private String interviewInstructions;
}
