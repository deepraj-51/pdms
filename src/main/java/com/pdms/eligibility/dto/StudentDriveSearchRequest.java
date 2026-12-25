package com.pdms.eligibility.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record StudentDriveSearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 180) String search,
        Boolean eligible,
        @Pattern(regexp = "id|jobRole|companyName|deadline|ctcLpa|createdAt",
                message = "Sort by id, jobRole, companyName, deadline, ctcLpa or createdAt") String sortBy,
        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc") String direction
) {
    public StudentDriveSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
