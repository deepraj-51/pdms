package com.pdms.auth.service;

import com.pdms.auth.entity.InvitationToken;
import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.user.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class InvitationService {

    private final EntityManager entityManager;
    private final InvitationTokenRepository tokens;
    private final InvitationTokenGenerator generator;
    private final Duration lifetime;

    public InvitationService(
            EntityManager entityManager,
            InvitationTokenRepository tokens,
            InvitationTokenGenerator generator,
            @Value("${app.invitation.lifetime:24h}") Duration lifetime) {
        if (lifetime.isNegative() || lifetime.isZero()) {
            throw new IllegalArgumentException("Invitation lifetime must be positive");
        }
        this.entityManager = entityManager;
        this.tokens = tokens;
        this.generator = generator;
        this.lifetime = lifetime;
    }

    // Capture the recipient under the same account lock as issuance.
    public record IssuedInvitation(String email, String token, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedInvitation[REDACTED]";
        }
    }

    @Transactional
    public IssuedInvitation createInvitation(Long userId) {
        // Serialize requests for this account, including when no invitation exists yet.
        User user = entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) {
            throw new ResourceNotFoundException("User not found");
        }
        if (!user.isActive()) {
            throw new ConflictException("Cannot invite an inactive user");
        }
        if (user.getPasswordHash() != null) {
            throw new ConflictException("User has already set a password");
        }

        entityManager.refresh(user);
        if (!user.isProfileConfigured()) {
            throw new ConflictException("Complete the required account profile before inviting this user");
        }

        // Use one instant at PostgreSQL precision for revocation, issuance and expiry.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        tokens.revokeOutstanding(userId, now);
        String rawToken = generator.generate();
        Instant expiresAt = now.plus(lifetime);
        tokens.save(InvitationToken.create(user, generator.hash(rawToken), now, expiresAt));
        return new IssuedInvitation(user.getEmail(), rawToken, expiresAt);
    }
}
