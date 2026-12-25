package com.pdms.drive.dto;

import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;
import jakarta.validation.constraints.*;

import java.util.Locale;

public record DriveSearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 180) String search,
        @Positive Long companyId,
        DriveStatus status,
        DriveType driveType,
        @Min(2000) @Max(2200) Short batchYear,
        @Size(max = 20) String branchCode,
        @Pattern(regexp = "id|jobRole|companyName|deadline|ctcLpa|createdAt|updatedAt",
                message = "Sort by id, jobRole, companyName, deadline, ctcLpa, createdAt or updatedAt")
        String sortBy,
        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc")
        String direction
) {
    public DriveSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        branchCode = branchCode == null || branchCode.isBlank() ? null : branchCode.strip().toUpperCase(Locale.ROOT);
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
