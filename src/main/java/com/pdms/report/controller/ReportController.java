package com.pdms.report.controller;

import com.pdms.common.dto.PageResponse;
import com.pdms.report.dto.ReportDtos.*;
import com.pdms.report.repository.ReportRepository.Export;
import com.pdms.report.service.ReportService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/placements/branches")
    public List<Branch> branches(@Valid @ModelAttribute Scope scope) {
        return reports.branches(scope);
    }

    @GetMapping("/placements/companies")
    public List<Company> companies(@Valid @ModelAttribute Scope scope) {
        return reports.companies(scope);
    }

    @GetMapping("/placements/packages")
    public Packages packages(@Valid @ModelAttribute Scope scope) {
        return reports.packages(scope);
    }

    @GetMapping("/placements/trends")
    public List<Trend> trends(@Valid @ModelAttribute Scope scope) {
        return reports.trends(scope);
    }

    @GetMapping("/placements/monthly")
    public List<Month> monthly(@Valid @ModelAttribute Scope scope) {
        return reports.monthly(scope);
    }

    @GetMapping("/placements/funnel")
    public Funnel funnel(@Valid @ModelAttribute Scope scope) {
        return reports.funnel(scope);
    }

    @GetMapping("/placements/drives")
    public List<Drive> drives(@Valid @ModelAttribute Scope scope) {
        return reports.drives(scope);
    }

    @GetMapping("/students/placed")
    public PageResponse<StudentRow> placed(@Valid @ModelAttribute Scope scope, @Valid @ModelAttribute StudentSearch search) {
        return reports.students(scope,search,true);
    }

    @GetMapping("/students/unplaced")
    public PageResponse<StudentRow> unplaced(@Valid @ModelAttribute Scope scope, @Valid @ModelAttribute StudentSearch search) {
        return reports.students(scope,search,false);
    }

    @GetMapping("/students/placed/export")
    public void placedCsv(@Valid @ModelAttribute Scope scope, @Valid @ModelAttribute StudentSearch search,
                          HttpServletResponse response) throws IOException {
        export(Export.PLACED,scope,search,response);
    }

    @GetMapping("/students/unplaced/export")
    public void unplacedCsv(@Valid @ModelAttribute Scope scope, @Valid @ModelAttribute StudentSearch search,
                          HttpServletResponse response) throws IOException {
        export(Export.UNPLACED,scope,search,response);
    }

    @GetMapping("/placements/branches/export")
    public void branchesCsv(@Valid @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.BRANCHES,scope,null,response);
    }

    @GetMapping("/placements/companies/export")
    public void companiesCsv(@Valid @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.COMPANIES,scope,null,response);
    }

    @GetMapping("/placements/packages/export")
    public void packagesCsv(@Valid @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.PACKAGES,scope,null,response);
    }

    @GetMapping("/placements/drives/export")
    public void drivesCsv(@Valid @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.DRIVES,scope,null,response);
    }

    private void export(Export report, Scope scope, StudentSearch search, HttpServletResponse response) throws IOException {
        var writer = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        reports.export(report,scope,search,() -> {
            response.setContentType("text/csv;charset=UTF-8");
            response.setHeader("Content-Disposition","attachment; filename="+report.name().toLowerCase(Locale.ROOT)+".csv");
            return writer;
        });
    }
}
