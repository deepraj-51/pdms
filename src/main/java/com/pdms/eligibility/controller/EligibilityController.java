package com.pdms.eligibility.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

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

    @Operation(tags = "Eligibility", summary = "List my drives and eligibility decisions")
    @GetMapping("/students/me/drives")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<EligibilityResponse> availableDrives(@Valid @ParameterObject @ModelAttribute StudentDriveSearchRequest request) {
        return service.availableDrives(request);
    }

    @Operation(tags = "Eligibility", summary = "Check my eligibility for a drive",
            description = "Reasons cover verification, academics, deadlines, prior applications and the placement policy.")
    @GetMapping("/students/me/drives/{driveId:\\d+}/eligibility")
    @PreAuthorize("hasRole('STUDENT')")
    public EligibilityResponse checkMine(@PathVariable long driveId) {
        return service.checkMine(driveId);
    }

    @Operation(tags = "Eligibility", summary = "Check a student against drive rules",
            description = "When enabled, the new package must exceed twice the highest counted package minus one LPA.")
    @GetMapping("/drives/{driveId:\\d+}/students/{studentId:\\d+}/eligibility")
    @PreAuthorize("hasRole('TPO_ADMIN')")
    public EligibilityResponse checkStudent(@PathVariable long driveId, @PathVariable long studentId) {
        return service.checkStudent(studentId, driveId);
    }
}
