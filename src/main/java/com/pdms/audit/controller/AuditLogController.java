package com.pdms.audit.controller;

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

    @GetMapping
    public PageResponse<Summary> list(@Valid @ModelAttribute AuditSearchRequest request) {
        return service.list(request);
    }

    @GetMapping("/{id:\\d+}")
    public Detail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @GetMapping("/options")
    public Options options() {
        return service.options();
    }
}
