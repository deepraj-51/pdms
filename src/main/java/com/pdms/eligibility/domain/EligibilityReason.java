package com.pdms.eligibility.domain;

public record EligibilityReason(Code code, String message) {
    public enum Code {
        STUDENT_NOT_VERIFIED,
        DRIVE_NOT_OPEN,
        DEADLINE_PASSED,
        BRANCH_NOT_ELIGIBLE,
        BATCH_MISMATCH,
        CGPA_BELOW_MINIMUM,
        BACKLOG_LIMIT_EXCEEDED,
        PLACEMENT_POLICY_FAILED,
        ALREADY_APPLIED
    }
}
