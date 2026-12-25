package com.pdms.recruiter.controller;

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

    @PostMapping
    public ResponseEntity<RecruiterResponse> createRecruiter(@Valid @RequestBody CreateRecruiterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRecruiter(request));
    }

    @GetMapping
    public PageResponse<RecruiterResponse> getRecruiters(@Valid @ModelAttribute RecruiterSearchRequest request) {
        return service.getRecruiters(request);
    }

    @GetMapping("/{id:\\d+}")
    public RecruiterResponse getRecruiterById(@PathVariable Long id) {
        return service.getRecruiterById(id);
    }

    @PutMapping("/{id:\\d+}")
    public RecruiterResponse updateRecruiter(@PathVariable Long id, @Valid @RequestBody UpdateRecruiterRequest request) {
        return service.updateRecruiter(id, request);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('COMPANY_RECRUITER')")
    public RecruiterResponse getMyProfile() {
        return service.getMyProfile();
    }
}
