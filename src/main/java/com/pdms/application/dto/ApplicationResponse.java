package com.pdms.application.dto;

import com.pdms.application.entity.Application;
import com.pdms.application.entity.ApplicationStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record ApplicationResponse(Long id, Long driveId, String companyName, String jobRole, BigDecimal ctcLpa,
                                  ApplicationStatus status, Instant appliedAt, Instant withdrawnAt) {
    public static ApplicationResponse from(Application application) {
        var drive = application.getDrive();
        return new ApplicationResponse(application.getId(), drive.getId(), drive.getCompany().getName(),
                drive.getJobRole(), drive.getCtcLpa(), application.getStatus(),
                application.getAppliedAt(), application.getWithdrawnAt());
    }
}
