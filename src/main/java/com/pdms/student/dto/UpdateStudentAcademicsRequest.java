package com.pdms.student.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateStudentAcademicsRequest(

        @NotBlank(message = "Branch code is required")
        @Size(max = 20, message = "Branch code must not exceed 20 characters")
        String branchCode,

        @NotNull(message = "Batch year is required")
        @Min(value = 2000, message = "Batch year must be at least 2000")
        @Max(value = 2200, message = "Batch year must not exceed 2200")
        Short batchYear,

        @NotNull(message = "CGPA is required")
        @DecimalMin(value = "0", message = "CGPA cannot be negative")
        @DecimalMax(value = "10", message = "CGPA must not exceed 10")
        @Digits(integer = 2, fraction = 2, message = "CGPA must have at most two integer and two fractional digits")
        BigDecimal cgpa,

        @NotNull(message = "Backlogs are required")
        @Min(value = 0, message = "Backlogs cannot be negative")
        Integer backlogs

) {}
