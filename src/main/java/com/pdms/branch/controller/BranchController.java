package com.pdms.branch.controller;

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

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BranchResponse create(@Valid @RequestBody BranchRequest request) {
        return service.create(request);
    }

    @GetMapping
    public PageResponse<BranchResponse> list(@Valid @ModelAttribute BranchSearchRequest request) {
        return service.list(request);
    }

    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public List<BranchResponse.Option> options() {
        return service.options();
    }

    @GetMapping("/{id:\\d+}")
    public BranchResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PutMapping("/{id:\\d+}")
    public BranchResponse rename(@PathVariable Long id, @Valid @RequestBody BranchRequest.Rename request) {
        return service.rename(id, request);
    }

    @PutMapping("/{id:\\d+}/status")
    public BranchResponse changeStatus(@PathVariable Long id, @Valid @RequestBody BranchRequest.Status request) {
        return service.changeStatus(id, request.active());
    }
}
