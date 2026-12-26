package com.pdms.student.dto;

import com.pdms.student.entity.Student;
import java.math.BigDecimal;
import java.time.Instant;

public record AdminStudentResponse(
        Long userId,
        String email,
        boolean active,
        boolean passwordConfigured,
        Long id,
        String rollNo,
        String fullName,
        String branchCode,
        String branchName,
        Short batchYear,
        BigDecimal cgpa,
        Integer backlogs,
        boolean verified,
        Instant verifiedAt
) {
    public static AdminStudentResponse from(Student student) {
        var account = student.getUser();
        return new AdminStudentResponse(account.getId(), account.getEmail(), account.isActive(),
                account.getPasswordHash() != null, student.getId(), student.getRollNo(), student.getFullName(),
                student.getBranch().getCode(), student.getBranch().getName(), student.getBatchYear(),
                student.getCgpa(), student.getBacklogs(), student.isVerified(), student.getVerifiedAt());
    }
}
