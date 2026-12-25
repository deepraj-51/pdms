package com.pdms.eligibility.controller;

import com.pdms.common.dto.PageResponse;
import com.pdms.eligibility.dto.EligibilityResponse;
import com.pdms.eligibility.dto.StudentDriveSearchRequest;
import com.pdms.eligibility.service.EligibilityService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class EligibilityController {
    private final EligibilityService service;

    public EligibilityController(EligibilityService service) {
        this.service = service;
    }

    @GetMapping("/students/me/drives")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<EligibilityResponse> availableDrives(@Valid @ModelAttribute StudentDriveSearchRequest request) {
        return service.availableDrives(request);
    }

    @GetMapping("/students/me/drives/{driveId:\\d+}/eligibility")
    @PreAuthorize("hasRole('STUDENT')")
    public EligibilityResponse checkMine(@PathVariable long driveId) {
        return service.checkMine(driveId);
    }

    @GetMapping("/drives/{driveId:\\d+}/students/{studentId:\\d+}/eligibility")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public EligibilityResponse checkStudent(@PathVariable long driveId, @PathVariable long studentId) {
        return service.checkStudent(studentId, driveId);
    }
}
