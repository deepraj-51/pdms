package com.pdms.auth.service;

import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.common.exception.ConflictException;
import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "app.invitation.lifetime=2h")
@Transactional
class InvitationServiceTest {

    @Autowired private InvitationService invitations;
    @Autowired private InvitationTokenGenerator generator;
    @Autowired private InvitationTokenRepository tokens;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;

    @Autowired private org.springframework.jdbc.core.JdbcTemplate db;

    @Test
    void incompleteProfilesCannotBeInvited() {
        Long id = users.save(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", Role.COMPANY_RECRUITER)).getId();
        assertThrows(ConflictException.class, () -> invitations.createInvitation(id));
    }

    private Long newAccount() {
        Long id = users.save(User.createInvitedUser(UUID.randomUUID() + "@example.com", Role.STUDENT)).getId();
        com.pdms.ProfileFixture.student(db, id);
        return id;
    }

    @Test
    void reissueRevokesPreviousTokenAndRollsBackWithCaller() {
        Long id = newAccount();
        byte[] first = generator.hash(invitations.createInvitation(id).token());
        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        byte[] second = generator.hash(invitations.createInvitation(id).token());
        Instant after = Instant.now();
        tokens.flush();
        entityManager.clear();

        var previous = tokens.findByTokenHash(first).orElseThrow();
        var current = tokens.findByTokenHash(second).orElseThrow();
        assertNotNull(previous.getRevokedAt());
        assertFalse(previous.getRevokedAt().isBefore(previous.getCreatedAt()));
        assertEquals(previous.getRevokedAt(), current.getCreatedAt());
        assertNull(previous.getUsedAt());
        assertNull(current.getRevokedAt());
        assertNull(current.getUsedAt());
        assertEquals(id, current.getUser().getId());
        assertEquals(previous.getRevokedAt().plus(Duration.ofHours(2)), current.getExpiresAt());
        assertFalse(previous.getRevokedAt().isBefore(before));
        assertFalse(previous.getRevokedAt().isAfter(after));

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertTrue(tokens.findByTokenHash(first).isEmpty());
        assertTrue(tokens.findByTokenHash(second).isEmpty());
    }

    @Test
    void rejectsMissingAccount() {
        assertThrows(ResourceNotFoundException.class, () -> invitations.createInvitation(-1L));
    }

    @Test
    void rejectsInactiveAccount() {
        Long id = newAccount();
        entityManager.createNativeQuery("update users set is_active = false where id = :id")
                .setParameter("id", id).executeUpdate();
        entityManager.clear();
        assertThrows(ConflictException.class, () -> invitations.createInvitation(id));
    }

    @Test
    void rejectsAccountWithPassword() {
        Long id = newAccount();
        entityManager.createNativeQuery("""
                update users set password_hash = :hash, password_set_at = current_timestamp
                where id = :id
                """).setParameter("hash", UUID.randomUUID().toString()).setParameter("id", id).executeUpdate();
        entityManager.clear();
        assertThrows(ConflictException.class, () -> invitations.createInvitation(id));
    }
}
