package com.pdms.report.service;

import com.pdms.common.dto.PageResponse;
import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.report.dto.ReportDtos.*;
import com.pdms.report.repository.ReportRepository;
import com.pdms.report.repository.ReportRepository.Export;
import com.pdms.user.entity.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.io.Writer;
import java.util.*;
import java.util.function.Supplier;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class ReportService {
    private final DashboardService dashboard;
    private final ReportRepository reports;
    private final AuditLogRepository audit;
    private final ObjectMapper json;

    public ReportService(DashboardService dashboard, ReportRepository reports, AuditLogRepository audit, ObjectMapper json) {
        this.dashboard = dashboard;
        this.reports = reports;
        this.audit = audit;
        this.json = json;
    }

    public List<Branch> branches(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.branches(scope);
    }

    public List<Company> companies(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.companies(scope);
    }

    public Packages packages(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.packages(scope);
    }

    public List<Trend> trends(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.trends(scope);
    }

    public List<Month> monthly(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.monthly(scope);
    }

    public Funnel funnel(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.funnel(scope);
    }

    public List<Drive> drives(Scope scope) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.drives(scope);
    }

    public PageResponse<StudentRow> students(Scope scope, StudentSearch search, boolean placed) {
        dashboard.actor(Role.TPO_ADMIN);
        return reports.students(scope,search,placed);
    }

    @Transactional(isolation=Isolation.REPEATABLE_READ)
    public void export(Export report, Scope scope, StudentSearch search, Supplier<Writer> output) {
        long actor = dashboard.actor(Role.TPO_ADMIN);
        var details = new LinkedHashMap<String,Object>();
        details.put("report",report);
        details.put("filters",scope);
        if (search!=null) {
            // Search can contain names or roll numbers. Keep the raw text out of the audit record.
            details.put("searchApplied",search.search()!=null);
            details.put("sortBy",search.sortBy());
            details.put("direction",search.direction());
        }
        audit.reportExport(actor,report.auditId,json.writeValueAsString(details));
        reports.export(report,scope,search,output.get());
    }
}
