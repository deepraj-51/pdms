package com.pdms.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;

public record AccountResponse(Long id, String email, Role role, boolean active, boolean passwordConfigured,
                              boolean profileConfigured, OffsetDateTime createdAt) {
    public static AccountResponse from(User user) {
        return new AccountResponse(user.getId(), user.getEmail(), user.getRole(), user.isActive(),
                user.getPasswordHash() != null, user.isProfileConfigured(), user.getCreatedAt());
    }

    @Schema(name = "AccountStatus")
    public record Status(@NotNull Boolean active) {}
}
