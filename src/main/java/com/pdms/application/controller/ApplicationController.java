package com.pdms.application.controller;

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

    @PostMapping("/drives/{driveId:\\d+}/applications")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApplicationResponse> apply(@PathVariable Long driveId) {
        var result = commands.apply(driveId);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.application());
    }

    @PutMapping("/applications/{id:\\d+}/withdraw")
    @PreAuthorize("hasRole('STUDENT')")
    public ApplicationResponse withdraw(@PathVariable Long id) {
        return commands.withdraw(id);
    }

    @GetMapping("/students/me/applications")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<ApplicationResponse> mine(@Valid @ModelAttribute ApplicationSearchRequest request) {
        return queries.mine(request);
    }

    @GetMapping("/students/me/applications/{id:\\d+}")
    @PreAuthorize("hasRole('STUDENT')")
    public ApplicationResponse ownDetail(@PathVariable Long id) {
        return queries.ownDetail(id);
    }

    @GetMapping("/drives/{driveId:\\d+}/applications")
    @PreAuthorize("hasAnyRole('TPO_ADMIN', 'COMPANY_RECRUITER')")
    public PageResponse<?> applicants(@PathVariable Long driveId, @Valid @ModelAttribute ApplicationSearchRequest request) {
        return queries.applicants(driveId, request);
    }

    @GetMapping("/applications/{id:\\d+}")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ApplicantResponse detail(@PathVariable Long id) {
        return queries.adminDetail(id);
    }

    @GetMapping("/drives/{driveId:\\d+}/applications/stats")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public ApplicationStatsResponse statistics(@PathVariable Long driveId) {
        return queries.statistics(driveId);
    }

    @GetMapping("/drives/{driveId:\\d+}/applications/export")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public void export(@PathVariable Long driveId, @Valid @ModelAttribute ApplicationSearchRequest request,
                       HttpServletResponse response) throws IOException {
        var output = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
        exports.export(driveId, request, () -> {
            response.setContentType("text/csv;charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=\"drive-" + driveId + "-applicants.csv\"");
            return output;
        });
    }
}
