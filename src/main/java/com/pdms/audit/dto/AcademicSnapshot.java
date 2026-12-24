package com.pdms.audit.dto;

import com.pdms.student.entity.Student;

import java.math.BigDecimal;
import java.time.Instant;

/** Copy values before mutation so the audit history never references a live JPA entity. */
public record AcademicSnapshot(
        Long studentId,
        String branchCode,
        Short batchYear,
        BigDecimal cgpa,
        Integer backlogs,
        boolean verified,
        Long verifiedByUserId,
        Instant verifiedAt
) {
    public static AcademicSnapshot capture(Student student) {
        return new AcademicSnapshot(
                student.getId(),
                student.getBranch().getCode(),
                student.getBatchYear(),
                student.getCgpa().stripTrailingZeros(),
                student.getBacklogs(),
                student.isVerified(),
                student.getVerifiedBy() == null ? null : student.getVerifiedBy().getId(),
                student.getVerifiedAt()
        );
    }
}
