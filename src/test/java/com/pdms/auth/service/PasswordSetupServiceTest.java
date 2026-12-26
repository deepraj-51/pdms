package com.pdms.auth.service;

import com.pdms.auth.dto.SetupPasswordRequest;
import com.pdms.auth.repository.InvitationTokenRepository;
import com.pdms.common.exception.BadRequestException;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class PasswordSetupServiceTest {

    @Autowired private PasswordSetupService setup;
    @Autowired private InvitationService invitations;
    @Autowired private InvitationTokenGenerator generator;
    @Autowired private InvitationTokenRepository tokens;
    @MockitoSpyBean private UserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactions;

    private final String email = UUID.randomUUID() + "@example.invalid";
    private Long id;
    private Long branch;

    @Test
    void missingProfilePreventsRedemption() {
        jdbc.update("delete from students where user_id=?", id);
        assertThrows(com.pdms.common.exception.BadRequestException.class, () -> setup.setupPassword(request));
        org.junit.jupiter.api.Assertions.assertNull(jdbc.queryForObject(
                "select password_hash from users where id=?", String.class, id));
    }
    private SetupPasswordRequest request;

    // Separate committed transactions let competing requests see the same invitation.
    @BeforeEach
    void invite() {
        id = users.save(User.createInvitedUser(email, Role.STUDENT)).getId();
        branch = com.pdms.ProfileFixture.student(jdbc, id);
        request = new SetupPasswordRequest(invitations.createInvitation(id).token(), UUID.randomUUID().toString());
    }

    @AfterEach
    void removeTestAccount() {
        transactions.executeWithoutResult(status -> {
            jdbc.update("delete from invitation_tokens where user_id = ?", id);
            com.pdms.ProfileFixture.remove(jdbc, id, branch);
            jdbc.update("delete from users where id = ? and email = ?", id, email);
        });
    }

    private void assertUnused() {
        assertNull(tokens.findByTokenHash(generator.hash(request.token())).orElseThrow().getUsedAt());
        assertNull(users.findById(id).orElseThrow().getPasswordHash());
    }

    @Test
    void rollsBackClaimIfPasswordUpdateAffectsNoRows() {
        doReturn(0).when(users).setInitialPassword(eq(id), anyString(), any());
        assertThrows(BadRequestException.class, () -> setup.setupPassword(request));
        verify(users).setInitialPassword(eq(id), anyString(), any());
        assertUnused();
    }

    @Test
    void onlyOneConcurrentRequestCanSetThePassword() throws Exception {
        var start = new CyclicBarrier(2);
        Callable<Boolean> attempt = () -> {
            start.await(10, TimeUnit.SECONDS);
            try {
                setup.setupPassword(request);
                return true;
            } catch (BadRequestException ex) {
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(attempt);
            var second = pool.submit(attempt);
            assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
        User saved = users.findById(id).orElseThrow();
        assertTrue(encoder.matches(request.password(), saved.getPasswordHash()));
        assertNotNull(saved.getPasswordSetAt());
        assertNotNull(tokens.findByTokenHash(generator.hash(request.token())).orElseThrow().getUsedAt());
        assertThrows(BadRequestException.class, () -> setup.setupPassword(request));
    }

    @Test
    void rejectsReplacedInvitation() {
        invitations.createInvitation(id);
        assertThrows(BadRequestException.class, () -> setup.setupPassword(request));
        assertUnused();
    }

    @Test
    void rejectsExpiredInvitation() {
        jdbc.update("""
                update invitation_tokens set created_at = now() - interval '2 hours',
                    expires_at = now() - interval '1 hour' where user_id = ?
                """, id);
        assertThrows(BadRequestException.class, () -> setup.setupPassword(request));
        assertUnused();
    }

    @Test
    void rejectsInactiveAccount() {
        jdbc.update("update users set is_active = false where id = ?", id);
        assertThrows(BadRequestException.class, () -> setup.setupPassword(request));
        assertUnused();
    }

    @Test
    void rejectsUnknownToken() {
        var unknown = new SetupPasswordRequest(generator.generate(), request.password());
        assertThrows(BadRequestException.class, () -> setup.setupPassword(unknown));
        assertUnused();
    }

    @Test
    void invalidPasswordDoesNotConsumeInvitation() {
        var invalid = new SetupPasswordRequest(request.token(), "");
        assertThrows(ConstraintViolationException.class, () -> setup.setupPassword(invalid));
        assertUnused();
    }
}
