package com.pdms.drive.dto;

import com.pdms.branch.entity.Branch;
import com.pdms.drive.entity.Drive;
import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DriveResponse(
        Long id, Long companyId, String companyName, String jobRole, DriveType driveType, BigDecimal ctcLpa,
        Short batchYear, BigDecimal minCgpa, Integer maxBacklogs, boolean apply2nMinus1Rule,
        Instant deadline, DriveStatus status, boolean acceptingApplications,
        List<String> branchCodes, List<Long> recruiterIds, Long createdByUserId, Long updatedByUserId,
        Instant publishedAt, Instant createdAt, Instant updatedAt
) {
    public static DriveResponse from(Drive drive, List<Long> recruiters, Instant now) {
        var company = drive.getCompany();
        var branches = drive.getBranches().stream().map(Branch::getCode).sorted().toList();
        return new DriveResponse(drive.getId(), company.getId(), company.getName(), drive.getJobRole(),
                drive.getDriveType(), drive.getCtcLpa(), drive.getBatchYear(), drive.getMinCgpa(),
                drive.getMaxBacklogs(), drive.isApply2nMinus1Rule(), drive.getDeadline(), drive.getStatus(),
                drive.getStatus() == DriveStatus.OPEN && now.isBefore(drive.getDeadline()),
                branches, List.copyOf(recruiters), drive.getCreatedByUserId(), drive.getUpdatedByUserId(),
                drive.getPublishedAt(), drive.getCreatedAt(), drive.getUpdatedAt());
    }
}
