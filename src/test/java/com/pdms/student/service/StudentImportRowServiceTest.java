package com.pdms.student.service;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.student.dto.StudentCsvRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class StudentImportRowServiceTest {
    @Autowired private StudentImportRowService service;
    @Autowired private JdbcTemplate db;
    @Autowired private TransactionTemplate transactions;

    private final String roll = UUID.randomUUID().toString();
    private final String email = roll + "@example.invalid";
    private final String otherEmail = "other-" + email;
    private final String code = "T" + roll.substring(0, 8).toUpperCase(Locale.ROOT);
    private Long branchId;

    @BeforeEach
    void createBranch() {
        branchId = db.queryForObject("INSERT INTO branches (code, name) VALUES (?, 'Test') RETURNING id",
                Long.class, code);
    }

    // REQUIRES_NEW commits independently, so a test transaction cannot clean up these fixtures.
    @AfterEach
    void cleanUp() {
        transactions.executeWithoutResult(status -> {
            db.update("DELETE FROM students WHERE branch_id = ? AND user_id IN (SELECT id FROM users WHERE email IN (?, ?))",
                    branchId, email, otherEmail);
            db.update("DELETE FROM users WHERE email IN (?, ?)", email, otherEmail);
            db.update("DELETE FROM branches WHERE id = ?", branchId);
        });
    }

    private StudentCsvRow row(String address, String number, String branch) {
        return new StudentCsvRow(address, number, "Test Student", branch,
                (short) 2027, new BigDecimal("8.50"), 1);
    }

    @Test
    void successfulRowCommitsEvenWhenCallerRollsBack() {
        transactions.executeWithoutResult(status -> {
            service.importRow(row(email, roll, code.toLowerCase(Locale.ROOT)));
            status.setRollbackOnly();
        });

        assertTrue(db.queryForObject("""
                SELECT u.role = 'STUDENT' AND u.is_active AND u.password_hash IS NULL
                   AND NOT s.is_verified AND s.verified_at IS NULL AND s.verified_by_user_id IS NULL
                   AND s.branch_id = ? AND s.batch_year = 2027 AND s.cgpa = 8.50 AND s.backlogs = 1
                FROM users u JOIN students s ON s.user_id = u.id WHERE u.email = ? AND s.roll_no = ?
                """, Boolean.class, branchId, email, roll));
    }

    @Test
    void duplicateRollAfterValidationRollsBackOnlyTheNewAccount() {
        service.importRow(row(email, roll, code));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.importRow(row(otherEmail, roll, code)));

        assertEquals(0, db.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, otherEmail));
        assertEquals(1, db.queryForObject("""
                SELECT count(*) FROM students s JOIN users u ON s.user_id = u.id
                WHERE s.roll_no = ? AND u.email = ?
                """, Integer.class, roll, email));
    }

    @Test
    void duplicateEmailCannotCreateAnotherProfile() {
        service.importRow(row(email, roll, code));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.importRow(row(email.toUpperCase(Locale.ROOT), "X" + roll, code)));
        assertEquals(1, db.queryForObject("SELECT count(*) FROM students WHERE branch_id = ?", Integer.class, branchId));
    }

    @Test
    void missingBranchLeavesNoAccount() {
        assertThrows(ResourceNotFoundException.class, () -> service.importRow(row(email, roll, "X" + code)));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email));
    }
}
