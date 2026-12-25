package com.pdms.branch.dto;

import com.pdms.branch.entity.Branch;
import java.time.Instant;

public record BranchResponse(Long id, String code, String name, boolean active, Instant createdAt, Instant updatedAt) {
    public static BranchResponse from(Branch branch) {
        return new BranchResponse(branch.getId(), branch.getCode(), branch.getName(), branch.isActive(),
                branch.getCreatedAt(), branch.getUpdatedAt());
    }

    public record Option(String code, String name) {}
}
