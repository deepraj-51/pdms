package com.pdms.company.dto;

import com.pdms.company.validation.CompanyWebsite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompanyRequest(
        @NotBlank(message = "Company name is required")
        @Size(max = 180, message = "Company name must not exceed 180 characters")
        String name,

        @CompanyWebsite
        @Size(max = 500, message = "Website must not exceed 500 characters")
        String website
) {
    public CompanyRequest {
        name = name == null ? null : name.strip();
        website = website == null || website.isBlank() ? null : website.strip();
    }
}
