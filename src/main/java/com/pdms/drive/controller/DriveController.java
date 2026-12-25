package com.pdms.drive.controller;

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

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DriveResponse create(@Valid @RequestBody DriveRequest request) {
        return service.create(request);
    }

    @GetMapping
    public PageResponse<DriveResponse> list(@Valid @ModelAttribute DriveSearchRequest request) {
        return service.list(request);
    }

    @GetMapping("/{id:\\d+}")
    public DriveResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PutMapping("/{id:\\d+}")
    public DriveResponse update(@PathVariable Long id, @Valid @RequestBody DriveRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id:\\d+}/status")
    public DriveResponse changeStatus(@PathVariable Long id, @Valid @RequestBody DriveStatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @PutMapping("/{id:\\d+}/recruiters")
    public DriveResponse assignRecruiters(@PathVariable Long id, @Valid @RequestBody DriveRecruitersRequest request) {
        return service.assignRecruiters(id, request);
    }
}
