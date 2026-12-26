package com.pdms.auth.service;

import com.pdms.audit.repository.AuditLogRepository;
import com.pdms.auth.dto.PasswordRequests;
import com.pdms.auth.entity.PasswordResetToken;
import com.pdms.auth.repository.PasswordResetRepository;
import com.pdms.common.exception.BadRequestException;
import com.pdms.common.security.CurrentUserService;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
public class PasswordService {
    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final InvitationTokenGenerator generator;
    private final PasswordEncoder encoder;
    private final AuditLogRepository audit;
    private final CurrentUserService current;
    private final ApplicationEventPublisher events;
    private final Duration lifetime;

    public PasswordService(UserRepository users, PasswordResetRepository resets, InvitationTokenGenerator generator,
                           PasswordEncoder encoder, AuditLogRepository audit, CurrentUserService current,
                           ApplicationEventPublisher events, @Value("${app.recovery.lifetime}") Duration lifetime) {
        if (lifetime.compareTo(Duration.ofSeconds(1)) < 0) {
            throw new IllegalArgumentException("Reset lifetime must be at least one second");
        }
        this.users = users;
        this.resets = resets;
        this.generator = generator;
        this.encoder = encoder;
        this.audit = audit;
        this.current = current;
        this.events = events;
        this.lifetime = lifetime;
    }

    public record Issued(String email, String token, Instant expiresAt) {
        @Override public String toString() { return "Issued[REDACTED]"; }
    }

    public record Changed(String email) {
        @Override public String toString() { return "Changed[REDACTED]"; }
    }

    @Transactional
    public Optional<Issued> issue(String email) {
        User user = users.lockByEmail(email).orElse(null);
        if (user == null || !user.isActive() || user.getPasswordHash() == null) {
            return Optional.empty();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Long id = user.getId();
        if (resets.countByUserIdAndCreatedAtAfter(id, now.minusSeconds(900)) >= 3) {
            return Optional.empty();
        }
        resets.revoke(id, now);
        String token = generator.generate();
        Instant expiry = now.plus(lifetime);
        resets.save(new PasswordResetToken(id, generator.hash(token), now, expiry));
        // An anonymous requester has not proved ownership of this account.
        audit.accountEvent(null, id, "PASSWORD_RESET_REQUESTED");
        return Optional.of(new Issued(user.getEmail(), token, expiry));
    }

    @Transactional
    public void reset(PasswordRequests.Reset request) {
        var token = resets.findByTokenHash(generator.hash(request.token())).orElseThrow(PasswordService::invalid);
        User user = users.findForUpdateById(token.getUserId()).orElseThrow(PasswordService::invalid);
        if (!user.isActive() || user.getPasswordHash() == null ||
                resets.redeem(token.getId(), Instant.now().truncatedTo(ChronoUnit.MICROS)) != 1) {
            throw invalid();
        }
        replace(user, request.newPassword(), "PASSWORD_RESET_COMPLETED");
    }

    @Transactional
    public void change(PasswordRequests.Change request) {
        User user = users.findForUpdateById(current.getCurrentUserId())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!user.isActive() || user.getPasswordHash() == null ||
                !encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        replace(user, request.newPassword(), "PASSWORD_CHANGED");
    }

    private void replace(User user, String password, String action) {
        if (encoder.matches(password, user.getPasswordHash())) {
            throw new BadRequestException("Choose a different password");
        }
        user.replacePassword(encoder.encode(password));
        resets.revoke(user.getId(), Instant.now());
        audit.accountEvent(user.getId(), user.getId(), action);
        events.publishEvent(new Changed(user.getEmail()));
    }

    private static BadRequestException invalid() {
        return new BadRequestException("Reset token is invalid or expired");
    }
}
