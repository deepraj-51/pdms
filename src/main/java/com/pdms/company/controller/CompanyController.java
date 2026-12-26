package com.pdms.company.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;

import com.pdms.common.dto.PageResponse;
import com.pdms.company.dto.CompanyRequest;
import com.pdms.company.dto.CompanyResponse;
import com.pdms.company.dto.CompanySearchRequest;
import com.pdms.company.service.CompanyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/companies")
@PreAuthorize("hasRole('TPO_ADMIN')")
public class CompanyController {
    private final CompanyService service;

    public CompanyController(CompanyService service) {
        this.service = service;
    }

    @Operation(tags = "Company management", summary = "Register a company")
    @PostMapping
    public ResponseEntity<CompanyResponse> createCompany(@Valid @RequestBody CompanyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCompany(request));
    }

    @Operation(tags = "Company management", summary = "Search companies")
    @GetMapping
    public PageResponse<CompanyResponse> getCompanies(@Valid @ParameterObject @ModelAttribute CompanySearchRequest request) {
        return service.getCompanies(request);
    }

    @Operation(tags = "Company management", summary = "View a company")
    @GetMapping("/{id:\\d+}")
    public CompanyResponse getCompanyById(@PathVariable Long id) {
        return service.getCompanyById(id);
    }

    @Operation(tags = "Company management", summary = "Update company name and website")
    @PutMapping("/{id:\\d+}")
    public CompanyResponse updateCompany(@PathVariable Long id, @Valid @RequestBody CompanyRequest request) {
        return service.updateCompany(id, request);
    }
}
