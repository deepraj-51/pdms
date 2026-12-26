package com.pdms.recruiter.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.common.dto.PageResponse;
import com.pdms.recruiter.dto.*;
import com.pdms.recruiter.service.RecruiterService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/recruiters")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class RecruiterController {
    private final RecruiterService service;

    public RecruiterController(RecruiterService service) {
        this.service = service;
    }

    @Operation(tags = "Recruiter management", summary = "Link a recruiter account to a company")
    @PostMapping
    public ResponseEntity<RecruiterResponse> createRecruiter(@Valid @RequestBody CreateRecruiterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRecruiter(request));
    }

    @Operation(tags = "Recruiter management", summary = "Search recruiters")
    @GetMapping
    public PageResponse<RecruiterResponse> getRecruiters(@Valid @ParameterObject @ModelAttribute RecruiterSearchRequest request) {
        return service.getRecruiters(request);
    }

    @Operation(tags = "Recruiter management", summary = "View a recruiter profile")
    @GetMapping("/{id:\\d+}")
    public RecruiterResponse getRecruiterById(@PathVariable Long id) {
        return service.getRecruiterById(id);
    }

    @Operation(tags = "Recruiter management", summary = "Update a recruiter profile",
            description = "Company transfers are blocked while a drive assignment exists.")
    @PutMapping("/{id:\\d+}")
    public RecruiterResponse updateRecruiter(@PathVariable Long id, @Valid @RequestBody UpdateRecruiterRequest request) {
        return service.updateRecruiter(id, request);
    }

    @Operation(tags = "Recruiter management", summary = "View my recruiter profile")
    @GetMapping("/me")
    @PreAuthorize("hasRole('COMPANY_RECRUITER')")
    public RecruiterResponse getMyProfile() {
        return service.getMyProfile();
    }
}
