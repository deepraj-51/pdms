package com.pdms.company.controller;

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

    @PostMapping
    public ResponseEntity<CompanyResponse> createCompany(@Valid @RequestBody CompanyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCompany(request));
    }

    @GetMapping
    public PageResponse<CompanyResponse> getCompanies(@Valid @ModelAttribute CompanySearchRequest request) {
        return service.getCompanies(request);
    }

    @GetMapping("/{id:\\d+}")
    public CompanyResponse getCompanyById(@PathVariable Long id) {
        return service.getCompanyById(id);
    }

    @PutMapping("/{id:\\d+}")
    public CompanyResponse updateCompany(@PathVariable Long id, @Valid @RequestBody CompanyRequest request) {
        return service.updateCompany(id, request);
    }
}
