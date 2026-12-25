package com.pdms.application.dto;

import com.pdms.application.entity.Application;
import com.pdms.application.entity.ApplicationStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record ApplicantResponse(Long applicationId, Long driveId, Long studentId, String rollNo,
                                String fullName, String email, String branchCode, Short batchYear,
                                BigDecimal cgpa, Integer backlogs, ApplicationStatus status,
                                Instant appliedAt, Instant withdrawnAt) {
    public static ApplicantResponse from(Application application) {
        var student = application.getStudent();
        return new ApplicantResponse(application.getId(), application.getDrive().getId(), student.getId(),
                student.getRollNo(), student.getFullName(), student.getUser().getEmail(), student.getBranch().getCode(),
                student.getBatchYear(), student.getCgpa(), student.getBacklogs(), application.getStatus(),
                application.getAppliedAt(), application.getWithdrawnAt());
    }
}
