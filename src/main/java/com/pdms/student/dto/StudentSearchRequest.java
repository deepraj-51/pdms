package com.pdms.student.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record StudentSearchRequest(
        @Min(value = 0, message = "Page must be nonnegative")
        Integer page,

        @Min(value = 1, message = "Page size must be at least 1")
        @Max(value = 100, message = "Page size must not exceed 100")
        Integer size,

        @Size(max = 150, message = "Search must not exceed 150 characters")
        String search,

        @Size(max = 20, message = "Branch code must not exceed 20 characters")
        String branchCode,

        @Min(value = 2000, message = "Batch year must be at least 2000")
        @Max(value = 2200, message = "Batch year must not exceed 2200")
        Short batchYear,

        Boolean verified,

        @Pattern(regexp = "id|fullName|rollNo|cgpa|batchYear|backlogs",
                message = "Sort by id, fullName, rollNo, cgpa, batchYear or backlogs")
        String sortBy,

        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc")
        String direction
) {
    public StudentSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip();
        branchCode = branchCode == null || branchCode.isBlank()
                ? null : branchCode.strip().toUpperCase(Locale.ROOT);
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
