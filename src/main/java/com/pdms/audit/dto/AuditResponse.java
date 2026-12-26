package com.pdms.audit.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AuditResponse {
    private AuditResponse() {}

    @Schema(name = "AuditSummary")
    public record Summary(long id, Long actorId, String actorEmail, String actorType, String action,
                          String entityType, long entityId, Instant createdAt) {}

    public record Detail(long id, Long actorId, String actorEmail, String actorType, String action,
                         String entityType, long entityId, Instant createdAt, Map<String,Object> details,
                         String reason) {}

    public record Options(List<String> actions, List<String> entityTypes, List<String> actorTypes) {}
}
