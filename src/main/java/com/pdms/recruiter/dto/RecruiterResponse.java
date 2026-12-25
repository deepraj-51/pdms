package com.pdms.recruiter.dto;

import com.pdms.recruiter.entity.RecruiterProfile;

import java.time.Instant;

public record RecruiterResponse(Long id, Long userId, String email, Long companyId, String companyName,
                                String designation, Instant createdAt) {
    public static RecruiterResponse from(RecruiterProfile profile) {
        var user = profile.getUser();
        var company = profile.getCompany();
        return new RecruiterResponse(profile.getId(), user.getId(), user.getEmail(), company.getId(),
                company.getName(), profile.getDesignation(), profile.getCreatedAt());
    }
}
