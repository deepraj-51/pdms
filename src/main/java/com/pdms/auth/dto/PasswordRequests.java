package com.pdms.auth.dto;

import com.pdms.auth.validation.SetupPassword;
import jakarta.validation.constraints.*;

public final class PasswordRequests {
    private PasswordRequests() {}

    public record Forgot(@NotBlank @Email @Size(max=255) String email) {
        @Override public String toString() { return "Forgot[REDACTED]"; }
    }

    public record Reset(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]") String token,
                        @NotBlank @SetupPassword String newPassword) {
        @Override public String toString() { return "Reset[REDACTED]"; }
    }

    public record Change(@NotBlank @Size(max=72) String currentPassword,
                         @NotBlank @SetupPassword String newPassword) {
        @Override public String toString() { return "Change[REDACTED]"; }
    }
}
