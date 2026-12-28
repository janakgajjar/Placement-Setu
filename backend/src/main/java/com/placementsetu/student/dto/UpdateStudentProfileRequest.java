package com.placementsetu.student.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Past;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Every field is optional — only fields provided in the request are updated (see StudentProfileServiceImpl). */
@Getter
@Setter
public class UpdateStudentProfileRequest {
    private String fullName;
    private String phone;
    private String gender;

    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    private String course;
    private String institution;
    private Short graduationYear;
    private String apparId;

    @DecimalMin(value = "0.0", message = "CGPA cannot be negative")
    @DecimalMax(value = "10.0", message = "CGPA cannot exceed 10")
    private BigDecimal cgpa;

    @Min(value = 0, message = "Backlogs cannot be negative")
    private Integer backlogs;

    private String address;
    private String linkedinUrl;
    private String githubUrl;
}
