package com.pdms.drive.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.common.dto.PageResponse;
import com.pdms.drive.dto.*;
import com.pdms.drive.service.DriveService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/drives")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class DriveController {
    private final DriveService service;

    public DriveController(DriveService service) {
        this.service = service;
    }

    @Operation(tags = "Placement drives", summary = "Create a draft drive",
            description = "Use active branch codes. Omit CTC for an internship and supply it for other drive types.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DriveResponse create(@Valid @RequestBody DriveRequest request) {
        return service.create(request);
    }

    @Operation(tags = "Placement drives", summary = "Search placement drives")
    @GetMapping
    public PageResponse<DriveResponse> list(@Valid @ParameterObject @ModelAttribute DriveSearchRequest request) {
        return service.list(request);
    }

    @Operation(tags = "Placement drives", summary = "View a placement drive")
    @GetMapping("/{id:\\d+}")
    public DriveResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(tags = "Placement drives", summary = "Edit drive configuration")
    @PutMapping("/{id:\\d+}")
    public DriveResponse update(@PathVariable Long id, @Valid @RequestBody DriveRequest request) {
        return service.update(id, request);
    }

    @Operation(tags = "Placement drives", summary = "Transition a drive to a new status",
            description = "Lifecycle rules apply. Publishing requires eligible branches and a future deadline.")
    @PutMapping("/{id:\\d+}/status")
    public DriveResponse changeStatus(@PathVariable Long id, @Valid @RequestBody DriveStatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @Operation(tags = "Placement drives", summary = "Replace assigned recruiters",
            description = "Only active recruiters from the drive company can be assigned.")
    @PutMapping("/{id:\\d+}/recruiters")
    public DriveResponse assignRecruiters(@PathVariable Long id, @Valid @RequestBody DriveRecruitersRequest request) {
        return service.assignRecruiters(id, request);
    }
}
