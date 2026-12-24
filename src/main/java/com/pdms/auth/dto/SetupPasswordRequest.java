package com.pdms.auth.dto;

import com.pdms.auth.validation.SetupPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SetupPasswordRequest(

        @NotBlank(message = "Invitation token is required")
        // 32 bytes encoded as unpadded Base64url leave two zero bits in the last symbol.
        @Pattern(regexp = "[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]", message = "Invalid invitation token format")
        String token,

        @NotBlank(message = "Password is required")
        @SetupPassword
        String password
) {
    @Override
    public String toString() {
        return "SetupPasswordRequest[REDACTED]";
    }
}
