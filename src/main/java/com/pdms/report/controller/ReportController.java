package com.pdms.report.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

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

    @Operation(tags = "Reports and analytics", summary = "Compare placements by branch")
    @GetMapping("/placements/branches")
    public List<Branch> branches(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.branches(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "Compare placements by company")
    @GetMapping("/placements/companies")
    public List<Company> companies(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.companies(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "View compensation statistics")
    @GetMapping("/placements/packages")
    public Packages packages(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.packages(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "Compare placement trends")
    @GetMapping("/placements/trends")
    public List<Trend> trends(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.trends(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "View monthly placement activity")
    @GetMapping("/placements/monthly")
    public List<Month> monthly(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.monthly(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "View the placement funnel")
    @GetMapping("/placements/funnel")
    public Funnel funnel(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.funnel(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "Compare drive performance")
    @GetMapping("/placements/drives")
    public List<Drive> drives(@Valid @ParameterObject @ModelAttribute Scope scope) {
        return reports.drives(scope);
    }

    @Operation(tags = "Reports and analytics", summary = "Search placed students")
    @GetMapping("/students/placed")
    public PageResponse<StudentRow> placed(@Valid @ParameterObject @ModelAttribute Scope scope, @Valid @ParameterObject @ModelAttribute StudentSearch search) {
        return reports.students(scope,search,true);
    }

    @Operation(tags = "Reports and analytics", summary = "Search unplaced students")
    @GetMapping("/students/unplaced")
    public PageResponse<StudentRow> unplaced(@Valid @ParameterObject @ModelAttribute Scope scope, @Valid @ParameterObject @ModelAttribute StudentSearch search) {
        return reports.students(scope,search,false);
    }

    @Operation(tags = "Reports and analytics", summary = "Download placed students as CSV")
    @GetMapping("/students/placed/export")
    public void placedCsv(@Valid @ParameterObject @ModelAttribute Scope scope, @Valid @ParameterObject @ModelAttribute StudentSearch search,
                          HttpServletResponse response) throws IOException {
        export(Export.PLACED,scope,search,response);
    }

    @Operation(tags = "Reports and analytics", summary = "Download unplaced students as CSV")
    @GetMapping("/students/unplaced/export")
    public void unplacedCsv(@Valid @ParameterObject @ModelAttribute Scope scope, @Valid @ParameterObject @ModelAttribute StudentSearch search,
                          HttpServletResponse response) throws IOException {
        export(Export.UNPLACED,scope,search,response);
    }

    @Operation(tags = "Reports and analytics", summary = "Download branch statistics as CSV")
    @GetMapping("/placements/branches/export")
    public void branchesCsv(@Valid @ParameterObject @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.BRANCHES,scope,null,response);
    }

    @Operation(tags = "Reports and analytics", summary = "Download company statistics as CSV")
    @GetMapping("/placements/companies/export")
    public void companiesCsv(@Valid @ParameterObject @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.COMPANIES,scope,null,response);
    }

    @Operation(tags = "Reports and analytics", summary = "Download package statistics as CSV")
    @GetMapping("/placements/packages/export")
    public void packagesCsv(@Valid @ParameterObject @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
        export(Export.PACKAGES,scope,null,response);
    }

    @Operation(tags = "Reports and analytics", summary = "Download drive statistics as CSV")
    @GetMapping("/placements/drives/export")
    public void drivesCsv(@Valid @ParameterObject @ModelAttribute Scope scope, HttpServletResponse response) throws IOException {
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
