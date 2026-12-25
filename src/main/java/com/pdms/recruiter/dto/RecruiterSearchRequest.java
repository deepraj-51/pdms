package com.pdms.recruiter.dto;

import jakarta.validation.constraints.*;

import java.util.Locale;

public record RecruiterSearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 255) String search,
        @Positive Long companyId,
        @Pattern(regexp = "id|email|companyName|designation|createdAt",
                message = "Sort by id, email, companyName, designation or createdAt") String sortBy,
        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc") String direction
) {
    public RecruiterSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
