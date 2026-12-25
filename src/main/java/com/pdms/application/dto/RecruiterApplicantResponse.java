package com.pdms.application.dto;

import com.pdms.application.entity.Application;
import com.pdms.application.entity.ApplicationStatus;

public record RecruiterApplicantResponse(Long applicationId, String rollNo, String fullName,
                                          String branchCode, Short batchYear, ApplicationStatus status) {
    public static RecruiterApplicantResponse from(Application application) {
        var student = application.getStudent();
        return new RecruiterApplicantResponse(application.getId(), student.getRollNo(), student.getFullName(),
                student.getBranch().getCode(), student.getBatchYear(), application.getStatus());
    }
}
