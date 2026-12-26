package com.pdms.report.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.report.dto.ReportDtos.*;
import com.pdms.report.service.DashboardService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService dashboards;

    public DashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    @Operation(tags = "Dashboards", summary = "View the placement office dashboard")
    @GetMapping("/admin")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public AdminDashboard admin(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return dashboards.admin(scope);
    }

    @Operation(tags = "Dashboards", summary = "View my student dashboard")
    @GetMapping("/student")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentDashboard student() {
        return dashboards.student();
    }

    @Operation(tags = "Dashboards", summary = "View my company and assigned drives")
    @GetMapping("/recruiter")
    @PreAuthorize("hasRole('COMPANY_RECRUITER')")
    public RecruiterDashboard recruiter() {
        return dashboards.recruiter();
    }
}
