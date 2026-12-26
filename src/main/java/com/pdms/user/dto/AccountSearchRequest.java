package com.pdms.user.dto;

import com.pdms.user.entity.Role;
import jakarta.validation.constraints.*;
import java.util.Locale;

public record AccountSearchRequest(@Min(0) Integer page, @Min(1) @Max(100) Integer size,
        @Size(max=255) String search, Role role, Boolean active, Boolean passwordConfigured, Boolean profileConfigured,
        @Pattern(regexp="id|email|role|active|createdAt") String sortBy,
        @Pattern(regexp="asc|desc") String direction) {
    public AccountSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = search == null || search.isBlank() ? null : search.strip().toLowerCase(Locale.ROOT);
        sortBy = sortBy == null ? "id" : sortBy;
        direction = direction == null ? "asc" : direction.toLowerCase(Locale.ROOT);
    }
}
