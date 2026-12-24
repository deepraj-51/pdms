package com.pdms.auth.repository;

import com.pdms.auth.entity.InvitationToken;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class InvitationTokenRepositoryTest {

    @Autowired private InvitationTokenRepository tokens;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;

    private User newUser() {
        return users.save(User.createInvitedUser(UUID.randomUUID() + "@example.com", Role.STUDENT));
    }

    @Test
    void roundTripsDigestAndAllowsOnlyOneClaim() {
        User user = newUser();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        byte[] digest = new byte[32];
        InvitationToken token = InvitationToken.create(user, digest, now, now.plusSeconds(60));
        digest[0] = 1;
        tokens.saveAndFlush(token);
        entityManager.clear();

        InvitationToken stored = tokens.findByTokenHash(new byte[32]).orElseThrow();
        assertEquals(user.getId(), stored.getUser().getId());
        assertEquals(now, stored.getCreatedAt());
        assertEquals(1, tokens.markUsedIfValid(stored.getId(), now));
        assertEquals(0, tokens.markUsedIfValid(stored.getId(), now));
        assertEquals(0, tokens.revokeOutstanding(user.getId(), now));
        assertEquals(now, tokens.findById(stored.getId()).orElseThrow().getUsedAt());
    }

    @Test
    void rejectsAtExpiryAndAllowsReplacementAfterRevocation() {
        User user = newUser();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant expiry = now.plusSeconds(60);
        Long id = tokens.save(InvitationToken.create(user, new byte[32], now, expiry)).getId();

        assertEquals(0, tokens.markUsedIfValid(id, expiry));
        assertEquals(1, tokens.revokeOutstanding(user.getId(), expiry));
        byte[] replacement = new byte[32];
        replacement[0] = 1;
        Long next = tokens.saveAndFlush(InvitationToken.create(user, replacement, expiry, expiry.plusSeconds(60))).getId();
        assertEquals(1, tokens.revokeOutstanding(user.getId(), expiry));
        assertEquals(0, tokens.markUsedIfValid(next, expiry.plusSeconds(1)));
    }
}
