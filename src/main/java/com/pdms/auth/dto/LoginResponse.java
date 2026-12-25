
package com.pdms.auth.dto;

import com.pdms.user.entity.Role;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String email,
        Role role
) {
    @Override public String toString() { return "LoginResponse[REDACTED]"; }
}
