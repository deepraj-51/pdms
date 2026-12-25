package com.pdms.eligibility.domain;

import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;

import java.math.BigDecimal;
import java.util.ArrayList;

import static com.pdms.eligibility.domain.EligibilityReason.Code.*;

public final class EligibilityEngine {
    private EligibilityEngine() {}

    public static BigDecimal threshold(BigDecimal highestOffer) {
        return highestOffer.multiply(BigDecimal.valueOf(2)).subtract(BigDecimal.ONE);
    }

    public static EligibilityResult evaluate(EligibilityContext context) {
        var student = context.student();
        var drive = context.drive();
        var reasons = new ArrayList<EligibilityReason>();

        if (!student.verified()) {
            reasons.add(new EligibilityReason(STUDENT_NOT_VERIFIED, "Your academic information has not been verified."));
        }
        if (drive.status() != DriveStatus.OPEN) {
            reasons.add(new EligibilityReason(DRIVE_NOT_OPEN, "This drive is not open for applications."));
        }
        if (!context.now().isBefore(drive.deadline())) {
            reasons.add(new EligibilityReason(DEADLINE_PASSED, "The application deadline has passed."));
        }
        if (!drive.branchAllowed()) {
            reasons.add(new EligibilityReason(BRANCH_NOT_ELIGIBLE, "Your branch is not eligible for this drive."));
        }
        if (student.batchYear() != drive.batchYear()) {
            reasons.add(new EligibilityReason(BATCH_MISMATCH, "This drive requires the " + drive.batchYear() + " batch."));
        }
        if (student.cgpa().compareTo(drive.minCgpa()) < 0) {
            reasons.add(new EligibilityReason(CGPA_BELOW_MINIMUM,
                    "Minimum CGPA is " + drive.minCgpa() + ". Your CGPA is " + student.cgpa() + "."));
        }
        if (student.backlogs() > drive.maxBacklogs()) {
            reasons.add(new EligibilityReason(BACKLOG_LIMIT_EXCEEDED,
                    "Maximum allowed backlogs is " + drive.maxBacklogs() + ". You have " + student.backlogs() + "."));
        }
        if (drive.apply2nMinus1Rule() && drive.driveType() != DriveType.INTERNSHIP
                && student.highestOfferLpa() != null) {
            var threshold = threshold(student.highestOfferLpa());
            if (drive.ctcLpa().compareTo(threshold) <= 0) {
                reasons.add(new EligibilityReason(PLACEMENT_POLICY_FAILED,
                        "The new package must exceed " + threshold.toPlainString() + " LPA under the 2n-1 rule."));
            }
        }
        if (drive.applicationStatus() != null && !"WITHDRAWN".equals(drive.applicationStatus())) {
            reasons.add(new EligibilityReason(ALREADY_APPLIED, "You already have an application for this drive."));
        }
        return new EligibilityResult(reasons);
    }
}
