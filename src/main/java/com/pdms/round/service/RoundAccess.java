package com.pdms.round.service;

import com.pdms.application.repository.ApplicationReportRepository;
import com.pdms.common.exception.*;
import com.pdms.common.security.CurrentUserService;
import com.pdms.drive.entity.*;
import com.pdms.drive.repository.DriveRepository;
import com.pdms.round.entity.Round;
import com.pdms.round.repository.RoundRepository;
import com.pdms.user.entity.*;
import com.pdms.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class RoundAccess {
    private final CurrentUserService current;
    private final UserRepository users;
    private final ApplicationReportRepository assignments;
    private final DriveRepository drives;
    private final RoundRepository rounds;

    public RoundAccess(CurrentUserService current, UserRepository users, ApplicationReportRepository assignments,
                       DriveRepository drives, RoundRepository rounds) {
        this.current = current;
        this.users = users;
        this.assignments = assignments;
        this.drives = drives;
        this.rounds = rounds;
    }

    private User caller() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return users.findByEmailIgnoreCase(current.getCurrentUserEmail())
                .filter(u -> u.isActive() && auth.getAuthorities().stream()
                        .anyMatch(a -> ("ROLE_" + u.getRole()).equals(a.getAuthority())))
                .orElseThrow(() -> new AccessDeniedException("Active account required"));
    }

    long student() {
        var user = caller();
        if (user.getRole()!=Role.STUDENT) throw new AccessDeniedException("Student required");
        return user.getId();
    }

    long staff(long drive, boolean adminOnly) {
        var user = caller();
        if (user.getRole()==Role.TPO_ADMIN || (!adminOnly && user.getRole()==Role.COMPANY_RECRUITER
                && assignments.assigned(user.getId(), drive))) return user.getId();
        throw new AccessDeniedException("Drive access denied");
    }

    Drive lock(long id) {
        var drive = drives.findForUpdateById(id).orElseThrow(() -> new ResourceNotFoundException("Drive not found"));
        if (drive.getStatus()==DriveStatus.COMPLETED || drive.getStatus()==DriveStatus.CANCELLED)
            throw new ConflictException("Drive has ended");
        return drive;
    }

    record Edit(Drive drive, Round round, long actor) {}

    Edit edit(long id, boolean adminOnly) {
        // Resolve only the parent ID before waiting. Read all mutable state after acquiring its lock.
        long driveId = rounds.driveId(id).orElseThrow(() -> new ResourceNotFoundException("Round not found"));
        var drive = lock(driveId);
        long actor = staff(driveId, adminOnly);
        var round = rounds.findById(id).orElseThrow(() -> new ResourceNotFoundException("Round not found"));
        return new Edit(drive, round, actor);
    }
}
