package com.pdms.user.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.auth.repository.PasswordResetRepository;
import com.pdms.common.dto.PageResponse;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.user.dto.AccountResponse;
import com.pdms.user.dto.AccountSearchRequest;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AccountService {
    private final UserRepository users;
    private final InvitationTokenRepository invitations;
    private final PasswordResetRepository resets;
    private final CurrentUserService current;
    private final AuditLogRepository audit;

    public AccountService(UserRepository users, InvitationTokenRepository invitations, PasswordResetRepository resets,
                          CurrentUserService current, AuditLogRepository audit) {
        this.users = users;
        this.invitations = invitations;
        this.resets = resets;
        this.current = current;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountResponse> list(AccountSearchRequest request) {
        Specification<User> filter = Specification.unrestricted();
        if (request.search() != null) {
            filter = filter.and((u,q,cb) -> cb.gt(cb.locate(cb.lower(u.get("email")), request.search()), 0));
        }
        if (request.role() != null) {
            filter = filter.and((u,q,cb) -> cb.equal(u.get("role"), request.role()));
        }
        if (request.active() != null) {
            filter = filter.and((u,q,cb) -> cb.equal(u.get("active"), request.active()));
        }
        if (request.passwordConfigured() != null) {
            filter = filter.and((u,q,cb) -> request.passwordConfigured()
                    ? cb.isNotNull(u.get("passwordHash")) : cb.isNull(u.get("passwordHash")));
        }
        if (request.profileConfigured() != null) {
            filter = filter.and((u,q,cb) -> cb.equal(u.get("profileConfigured"), request.profileConfigured()));
        }
        var sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sortBy());
        if (!request.sortBy().equals("id")) {
            sort = sort.and(Sort.by("id"));
        }
        return PageResponse.from(users.findAll(filter, PageRequest.of(request.page(), request.size(), sort))
                .map(AccountResponse::from));
    }

    @Transactional
    public AccountResponse status(Long id, boolean active) {
        Long actor = current.getCurrentUserId();
        if (!active && id.equals(actor)) {
            throw new ConflictException("You cannot deactivate your own account");
        }
        // Serialize simultaneous administrator changes and recheck the actor after waiting.
        var admins = users.findByRoleOrderById(Role.TPO_ADMIN);
        if (admins.stream().noneMatch(a -> a.getId().equals(actor) && a.isActive())) {
            throw new AccessDeniedException("Administrator access required");
        }
        User target = users.findForUpdateById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (target.isActive() == active) {
            return AccountResponse.from(target);
        }
        if (!active && target.getRole() == Role.TPO_ADMIN && admins.stream()
                .noneMatch(a -> !a.getId().equals(id) && a.isActive() && a.getPasswordHash() != null)) {
            throw new ConflictException("Keep at least one administrator with a configured password");
        }
        target.changeStatus(active);
        if (!active) {
            Instant now = Instant.now();
            resets.revoke(id, now);
            // The invitation bulk update flushes and clears the persistence context.
            invitations.revokeOutstanding(id, now);
        }
        audit.accountEvent(actor, id, active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED");
        return AccountResponse.from(target);
    }
}
