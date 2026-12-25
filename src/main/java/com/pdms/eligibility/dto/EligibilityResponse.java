package com.pdms.eligibility.dto;

import com.pdms.drive.entity.DriveType;
import com.pdms.eligibility.domain.EligibilityContext.DriveFacts;
import com.pdms.eligibility.domain.EligibilityReason;
import com.pdms.eligibility.domain.EligibilityResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record EligibilityResponse(long driveId, String companyName, String jobRole, DriveType driveType,
                                  BigDecimal ctcLpa, Instant deadline, boolean eligible,
                                  List<EligibilityReason> reasons) {
    public static EligibilityResponse from(DriveFacts drive, EligibilityResult result) {
        return new EligibilityResponse(drive.driveId(), drive.companyName(), drive.jobRole(), drive.driveType(),
                drive.ctcLpa(), drive.deadline(), result.eligible(), result.reasons());
    }
}
