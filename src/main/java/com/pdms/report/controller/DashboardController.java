package com.pdms.report.controller;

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

    @GetMapping("/admin")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public AdminDashboard admin(@Valid @ModelAttribute Scope scope) {
        return dashboards.admin(scope);
    }

    @GetMapping("/student")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentDashboard student() {
        return dashboards.student();
    }

    @GetMapping("/recruiter")
    @PreAuthorize("hasRole('COMPANY_RECRUITER')")
    public RecruiterDashboard recruiter() {
        return dashboards.recruiter();
    }
}
