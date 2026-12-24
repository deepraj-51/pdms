
package com.pdms.student.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record StudentResponse(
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
}
