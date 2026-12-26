package com.pdms.application.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.application.dto.*;
import com.pdms.application.service.ApplicationExportService;
import com.pdms.application.service.ApplicationQueryService;
import com.pdms.application.service.ApplicationService;
import com.pdms.common.dto.PageResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1")
public class ApplicationController {
    private final ApplicationService commands;
    private final ApplicationQueryService queries;
    private final ApplicationExportService exports;

    public ApplicationController(ApplicationService commands, ApplicationQueryService queries,
                                 ApplicationExportService exports) {
        this.commands = commands;
        this.queries = queries;
        this.exports = exports;
    }

    @Operation(tags = "Applications", summary = "Apply to an eligible drive",
            description = "Creates a new application (201) or reactivates a withdrawn one (200). Eligibility is rechecked at submission.")
    @PostMapping("/drives/{driveId:\\d+}/applications")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApplicationResponse> apply(@PathVariable Long driveId) {
        var result = commands.apply(driveId);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.application());
    }

    @Operation(tags = "Applications", summary = "Withdraw my application before the deadline")
    @PutMapping("/applications/{id:\\d+}/withdraw")
    @PreAuthorize("hasRole('STUDENT')")
    public ApplicationResponse withdraw(@PathVariable Long id) {
        return commands.withdraw(id);
    }

    @Operation(tags = "Applications", summary = "List my applications")
    @GetMapping("/students/me/applications")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<ApplicationResponse> mine(@Valid @ParameterObject @ModelAttribute ApplicationSearchRequest request) {
        return queries.mine(request);
    }

    @Operation(tags = "Applications", summary = "View my application")
    @GetMapping("/students/me/applications/{id:\\d+}")
    @PreAuthorize("hasRole('STUDENT')")
    public ApplicationResponse ownDetail(@PathVariable Long id) {
        return queries.ownDetail(id);
    }

    @Operation(tags = "Applications", summary = "List applicants for a drive",
            description = "Assigned recruiters receive a reduced view.")
    @GetMapping("/drives/{driveId:\\d+}/applications")
    @PreAuthorize("hasAnyRole('TPO_ADMIN', 'COMPANY_RECRUITER')")
    public PageResponse<?> applicants(@PathVariable Long driveId, @Valid @ParameterObject @ModelAttribute ApplicationSearchRequest request) {
        return queries.applicants(driveId, request);
    }

    @Operation(tags = "Applications", summary = "View applicant details")
    @GetMapping("/applications/{id:\\d+}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ApplicantResponse detail(@PathVariable Long id) {
        return queries.adminDetail(id);
    }

    @Operation(tags = "Applications", summary = "Count applications by status")
    @GetMapping("/drives/{driveId:\\d+}/applications/stats")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ApplicationStatsResponse statistics(@PathVariable Long driveId) {
        return queries.statistics(driveId);
    }

    @Operation(tags = "Applications", summary = "Download drive applicants as CSV")
    @GetMapping("/drives/{driveId:\\d+}/applications/export")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public void export(@PathVariable Long driveId, @Valid @ParameterObject @ModelAttribute ApplicationSearchRequest request,
                       HttpServletResponse response) throws IOException {
        var output = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        exports.export(driveId, request, () -> {
            response.setContentType("text/csv;charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=\"drive-" + driveId + "-applicants.csv\"");
            return output;
        });
    }
}
