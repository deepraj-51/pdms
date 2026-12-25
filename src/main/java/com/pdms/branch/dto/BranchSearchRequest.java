package com.pdms.branch.dto;

import jakarta.validation.constraints.*;
import java.util.Locale;

public record BranchSearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 120) String search,
        Boolean active,
        @Pattern(regexp = "id|name|code|active|createdAt|updatedAt") String sortBy,
        @Pattern(regexp = "asc|desc") String direction
) {
    public BranchSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip().toLowerCase(Locale.ROOT);
        sortBy = sortBy == null ? "code" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
