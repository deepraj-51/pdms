
package com.pdms.user.dto;

import com.pdms.user.entity.Role;
import java.time.OffsetDateTime;

public record UserResponse(

        Long id,
        String email,
        Role role,
        boolean active,
        boolean profileConfigured,
        OffsetDateTime createdAt

) {}
