package com.pdms.audit.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.Locale;

public record AuditSearchRequest(
        @Min(0) Integer page, @Min(1) @Max(100) Integer size,
        @Size(max=255) String search, @Positive Long actorId,
        @Pattern(regexp="USER|ANONYMOUS|SYSTEM|UNKNOWN") String actorType,
        @Size(max=80) String entityType, @Positive Long entityId,
        @Size(max=100) String action, LocalDate fromDate, LocalDate toDate,
        @Pattern(regexp="asc|desc") String direction) {

    public AuditSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        search = clean(search);
        actorType = upper(actorType);
        entityType = upper(entityType);
        action = upper(action);
        direction = direction == null ? "desc" : direction.strip().toLowerCase(Locale.ROOT);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String upper(String value) {
        String text = clean(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }
}
