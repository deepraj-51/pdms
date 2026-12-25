package com.pdms.drive.dto;

import com.pdms.drive.entity.DriveType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DriveRequest(
        @NotNull @Positive Long companyId,
        @NotBlank @Size(max = 180) String jobRole,
        @NotNull DriveType driveType,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal ctcLpa,
        @NotNull @Min(2000) @Max(2200) Short batchYear,
        @NotNull @DecimalMin("0") @DecimalMax("10") @Digits(integer = 2, fraction = 2) BigDecimal minCgpa,
        @NotNull @Min(0) Integer maxBacklogs,
        @NotNull Boolean apply2nMinus1Rule,
        @NotNull @Future Instant deadline,
        @NotEmpty List<@NotBlank @Size(max = 20) String> branchCodes
) {
    public DriveRequest {
        jobRole = jobRole == null ? null : jobRole.strip();
    }
}
