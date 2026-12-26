package com.pdms.audit.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.audit.dto.AuditResponse.*;
import com.pdms.audit.dto.AuditSearchRequest;
import com.pdms.audit.service.AuditLogService;
import com.pdms.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit-logs")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class AuditLogController {
    private final AuditLogService service;

    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    @Operation(tags = "Audit logs", summary = "Search the audit history",
            description = "Search by actor email or action. Pair entityId with entityType. Both dates are inclusive in Asia/Kolkata.")
    @GetMapping
    public PageResponse<Summary> list(@Valid @ParameterObject @ModelAttribute AuditSearchRequest request) {
        return service.list(request);
    }

    @Operation(tags = "Audit logs", summary = "View the approved fields of an audit snapshot")
    @GetMapping("/{id:\\d+}")
    public Detail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @Operation(tags = "Audit logs", summary = "List audit actions, entity types and actor types")
    @GetMapping("/options")
    public Options options() {
        return service.options();
    }
}
