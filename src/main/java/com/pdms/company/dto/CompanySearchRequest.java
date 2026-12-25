package com.pdms.company.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record CompanySearchRequest(
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size,
        @Size(max = 180) String search,
        @Pattern(regexp = "id|name|createdAt|updatedAt", message = "Sort by id, name, createdAt or updatedAt")
        String sortBy,
        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc")
        String direction
) {
    public CompanySearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
