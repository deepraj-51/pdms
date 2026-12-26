package com.pdms.auth.service;

import com.pdms.auth.dto.SetupPasswordRequest;
import com.pdms.auth.entity.InvitationToken;
import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.common.exception.BadRequestException;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.time.ZoneOffset;

@Service
@Validated
public class PasswordSetupService {

    private final InvitationTokenRepository tokens;
    private final InvitationTokenGenerator generator;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final EntityManager entityManager;

    public PasswordSetupService(InvitationTokenRepository tokens, InvitationTokenGenerator generator,
                                UserRepository users, PasswordEncoder encoder, EntityManager entityManager) {
        this.tokens = tokens;
        this.generator = generator;
        this.users = users;
        this.encoder = encoder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void setupPassword(@Valid SetupPasswordRequest request) {
        InvitationToken token = tokens.findByTokenHash(generator.hash(request.token()))
                .orElseThrow(PasswordSetupService::invalidInvitation);

        // Lock in the same order as invitation reissue: account first, then token.
        Long userId = token.getUser().getId();
        User user = entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || !user.isActive() || user.getPasswordHash() != null) {
            throw invalidInvitation();
        }

        entityManager.refresh(user);
        if (!user.isProfileConfigured()) {
            throw invalidInvitation();
        }

        Instant now = Instant.now();
        if (tokens.markUsedIfValid(token.getId(), now) != 1) {
            throw invalidInvitation();
        }
        String hash = encoder.encode(request.password());
        if (users.setInitialPassword(userId, hash, now.atOffset(ZoneOffset.UTC)) != 1) {
            throw invalidInvitation();
        }
    }

    private static BadRequestException invalidInvitation() {
        return new BadRequestException("Invitation is invalid or expired");
    }
}
