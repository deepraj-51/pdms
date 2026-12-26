package com.pdms.branch.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;
import java.util.Locale;

public record BranchRequest(@NotBlank @Size(max = 20) String code,
                            @NotBlank @Size(max = 120) String name) {
    public BranchRequest {
        code = code == null ? null : code.strip().toUpperCase(Locale.ROOT);
        name = name == null ? null : name.strip();
    }

    public record Rename(@NotBlank @Size(max = 120) String name,
                         @Null(message = "Branch code cannot be changed") String code) {
        public Rename {
            name = name == null ? null : name.strip();
        }
    }

    @Schema(name = "BranchStatus")
    public record Status(@NotNull Boolean active) {}
}
