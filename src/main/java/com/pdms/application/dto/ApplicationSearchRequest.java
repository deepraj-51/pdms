package com.pdms.application.dto;

import com.pdms.application.entity.ApplicationStatus;
import jakarta.validation.constraints.*;

import java.util.Locale;

public record ApplicationSearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 255) String search,
        ApplicationStatus status,
        @Size(max = 20) String branchCode,
        @Pattern(regexp = "id|appliedAt|status|companyName|jobRole|fullName|rollNo|cgpa",
                message = "Unsupported application sort field") String sortBy,
        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc") String direction
) {
    public ApplicationSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        branchCode = branchCode == null || branchCode.isBlank() ? null : branchCode.strip().toUpperCase(Locale.ROOT);
        sortBy = sortBy == null ? "appliedAt" : sortBy;
        direction = direction == null ? "desc" : direction.toLowerCase(Locale.ROOT);
    }
}
