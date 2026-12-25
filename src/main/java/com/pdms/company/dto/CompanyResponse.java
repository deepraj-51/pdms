package com.pdms.company.dto;

import com.pdms.company.entity.Company;

import java.time.Instant;

public record CompanyResponse(Long id, String name, String website, Instant createdAt, Instant updatedAt) {
    public static CompanyResponse from(Company company) {
        return new CompanyResponse(company.getId(), company.getName(), company.getWebsite(),
                company.getCreatedAt(), company.getUpdatedAt());
    }
}
