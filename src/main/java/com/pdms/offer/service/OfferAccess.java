package com.pdms.offer.service;

import com.pdms.application.repository.ApplicationReportRepository;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.user.entity.*;
import com.pdms.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class OfferAccess {
    private final UserRepository users;
    private final CurrentUserService current;
    private final ApplicationReportRepository assignments;
    private final DriveRepository drives;

    public OfferAccess(UserRepository users, CurrentUserService current, ApplicationReportRepository assignments,
                       DriveRepository drives) {
        this.users = users;
        this.current = current;
        this.assignments = assignments;
        this.drives = drives;
    }

    private User caller() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return users.findByEmailIgnoreCase(current.getCurrentUserEmail())
                .filter(u -> u.isActive() && auth.getAuthorities().stream()
                        .anyMatch(a -> ("ROLE_" + u.getRole()).equals(a.getAuthority())))
                .orElseThrow(() -> new AccessDeniedException("Active account required"));
    }

    long require(Role role) {
        var user = caller();
        if (user.getRole() != role) throw new AccessDeniedException("Insufficient permissions");
        return user.getId();
    }

    boolean isRecruiter(long drive) {
        var user = caller();
        if (user.getRole() == Role.TPO_ADMIN) {
            if (!drives.existsById(drive)) throw new ResourceNotFoundException("Drive not found");
            return false;
        }
        if (user.getRole() == Role.COMPANY_RECRUITER && assignments.assigned(user.getId(),drive)) return true;
        throw new AccessDeniedException("Drive access denied");
    }
}
