package com.pdms.audit.service;

import com.pdms.audit.dto.AcademicSnapshot;
import com.pdms.student.entity.Student;
import com.pdms.student.repository.StudentRepository;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AcademicAuditServiceTest {
    @Autowired private AcademicAuditService audit;
    @Autowired private UserRepository users;
    @Autowired private StudentRepository students;
    @Autowired private JdbcTemplate db;
    @Autowired private EntityManager entityManager;

    private User account(Role role) {
        return users.save(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", role));
    }

    private Student verifiedStudent(Long verifierId) {
        String roll = UUID.randomUUID().toString();
        Long branch = db.queryForObject("INSERT INTO branches (code, name) VALUES (?, 'Test') RETURNING id",
                Long.class, "TEST" + roll.substring(0, 8).toUpperCase(java.util.Locale.ROOT));
        Long id = db.queryForObject("""
                INSERT INTO students (user_id, roll_no, full_name, branch_id, batch_year, cgpa,
                                      backlogs, is_verified, verified_by_user_id, verified_at)
                VALUES (?, ?, 'Test Student', ?, 2027, 8.50, 1, true, ?, CURRENT_TIMESTAMP)
                RETURNING id
                """, Long.class, account(Role.STUDENT).getId(), roll, branch, verifierId);
        return students.findById(id).orElseThrow();
    }

    private int logCount(Long id) {
        return db.queryForObject("""
                SELECT count(*) FROM audit_logs WHERE entity_type = 'STUDENT' AND entity_id = ?
                """, Integer.class, id);
    }

    @Test
    void recordsEditorSeparatelyFromVerifierAndRollsBackWithStudent() {
        User editor = account(Role.TPO_ADMIN);
        Long verifierId = account(Role.TPO_ADMIN).getId();
        Student student = verifiedStudent(verifierId);
        Long id = student.getId();
        var previous = AcademicSnapshot.capture(student);
        student.updateAcademics(student.getBranch(), (short) 2027, new BigDecimal("9.15"), 0);

        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(editor.getEmail(), null, "ROLE_TPO_ADMIN"));
        try {
            audit.recordUpdate(previous, student);
        } finally {
            SecurityContextHolder.clearContext();
        }
        entityManager.flush();
        assertEquals(1, logCount(id));
        assertTrue(db.queryForObject("""
                SELECT user_id = ? AND action = 'STUDENT_ACADEMICS_UPDATED'
                    AND details @> '{"previous":{"cgpa":8.50,"backlogs":1,"verified":true},
                                     "updated":{"cgpa":9.15,"backlogs":0,"verified":false}}'::jsonb
                    AND (details #>> '{previous,verifiedByUserId}')::bigint = ?
                    AND details #>> '{previous,verifiedAt}' IS NOT NULL
                    AND details #>> '{updated,verifiedByUserId}' IS NULL
                    AND details #>> '{updated,verifiedAt}' IS NULL
                FROM audit_logs WHERE entity_type = 'STUDENT' AND entity_id = ?
                """, Boolean.class, editor.getId(), verifierId, id));

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertEquals(0, logCount(id));
        assertFalse(students.existsById(id));
    }

    @Test
    void logsNewVerifierAndExactTimeOnlyOnceAfterAcademicReset() {
        User original = account(Role.TPO_ADMIN);
        User verifier = account(Role.TPO_ADMIN);
        Student student = verifiedStudent(original.getId());
        student.updateAcademics(student.getBranch(), (short) 2027, new BigDecimal("9.15"), 0);
        var previous = AcademicSnapshot.capture(student);
        Instant time = Instant.parse("2026-01-15T09:30:00Z");

        assertTrue(student.verify(verifier, time));
        audit.recordVerification(previous, student);
        var verified = AcademicSnapshot.capture(student);
        assertFalse(student.verify(original, time.plusSeconds(60)));
        audit.recordVerification(verified, student);
        entityManager.flush();

        assertEquals(1, logCount(student.getId()));
        assertTrue(db.queryForObject("""
                SELECT a.user_id = ? AND a.action = 'STUDENT_VERIFIED'
                    AND (a.details ->> 'verifiedByUserId')::bigint = s.verified_by_user_id
                    AND (a.details ->> 'verifiedAt')::timestamptz = s.verified_at
                    AND s.verified_at = '2026-01-15T09:30:00Z'
                FROM audit_logs a JOIN students s ON s.id = a.entity_id
                WHERE a.entity_type = 'STUDENT' AND s.id = ?
                """, Boolean.class, verifier.getId(), student.getId()));
    }

    @Test
    void unchangedAcademicsDoNotProduceHistory() {
        Student student = verifiedStudent(account(Role.TPO_ADMIN).getId());
        audit.recordUpdate(AcademicSnapshot.capture(student), student);
        assertEquals(0, logCount(student.getId()));
    }
}
