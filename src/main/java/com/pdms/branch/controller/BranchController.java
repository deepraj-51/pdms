package com.pdms.branch.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.branch.dto.*;
import com.pdms.branch.service.BranchService;
import com.pdms.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/branches")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class BranchController {
    private final BranchService service;

    public BranchController(BranchService service) {
        this.service = service;
    }

    @Operation(tags = "Branch management", summary = "Create an active branch",
            description = "Codes are trimmed, uppercased and unique.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BranchResponse create(@Valid @RequestBody BranchRequest request) {
        return service.create(request);
    }

    @Operation(tags = "Branch management", summary = "Search active and inactive branches")
    @GetMapping
    public PageResponse<BranchResponse> list(@Valid @ParameterObject @ModelAttribute BranchSearchRequest request) {
        return service.list(request);
    }

    @Operation(tags = "Branch management", summary = "List active branch options")
    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public List<BranchResponse.Option> options() {
        return service.options();
    }

    @Operation(tags = "Branch management", summary = "View a branch")
    @GetMapping("/{id:\\d+}")
    public BranchResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(tags = "Branch management", summary = "Rename a branch",
            description = "Branch codes cannot be changed.")
    @PutMapping("/{id:\\d+}")
    public BranchResponse rename(@PathVariable Long id, @Valid @RequestBody BranchRequest.Rename request) {
        return service.rename(id, request);
    }

    @Operation(tags = "Branch management", summary = "Activate or deactivate a branch",
            description = "Inactive branches retain existing assignments and cannot receive new assignments.")
    @PutMapping("/{id:\\d+}/status")
    public BranchResponse changeStatus(@PathVariable Long id, @Valid @RequestBody BranchRequest.Status request) {
        return service.changeStatus(id, request.active());
    }
}
