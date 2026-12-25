package com.pdms.eligibility.domain;

import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;

import java.math.BigDecimal;
import java.time.Instant;

public record EligibilityContext(StudentFacts student, DriveFacts drive, Instant now) {
    public record StudentFacts(long studentId, long branchId, boolean verified, short batchYear,
                               BigDecimal cgpa, int backlogs, BigDecimal highestOfferLpa) {}

    public record DriveFacts(long driveId, String companyName, String jobRole, DriveType driveType,
                             BigDecimal ctcLpa, DriveStatus status, Instant deadline, boolean published,
                             boolean branchAllowed, short batchYear, BigDecimal minCgpa, int maxBacklogs,
                             boolean apply2nMinus1Rule, String applicationStatus) {}
}
