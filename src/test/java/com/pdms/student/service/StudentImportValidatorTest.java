package com.pdms.student.service;

import com.pdms.student.dto.StudentImportError;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class StudentImportValidatorTest {
    @Autowired private StudentCsvParser parser;
    @Autowired private StudentImportValidator validator;
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate db;

    private final String key = UUID.randomUUID().toString().substring(0, 12);
    private final String code = "T" + key.toUpperCase(Locale.ROOT);

    @BeforeEach
    void createBranch() {
        db.update("INSERT INTO branches (code, name) VALUES (?, 'Import Test')", code);
    }

    private String row(String name, String roll, String branch) {
        return name + key + "@example.invalid," + roll + key + ",Test Student," + branch + ",2027,8.50,0\n";
    }

    private StudentCsvParser.Result validate(String rows) {
        String csv = "email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs\n" + rows;
        return validator.validate(parser.parse(new MockMultipartFile("file", csv.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void rejectsEveryConflictingRowAndPreservesParserErrorsInOrder() {
        var result = validate(row("Alex", "A", code) + "too,few\n" + row("alex", "B", code)
                + row("Sam", "A", code) + row("Jo", "a", code.toLowerCase(Locale.ROOT)));

        assertEquals(1, result.rows().size());
        assertEquals(6, result.rows().getFirst().rowNumber());
        assertEquals(List.of(
                new StudentImportError(2, "email", "Duplicate email in CSV"),
                new StudentImportError(2, "rollNo", "Duplicate roll number in CSV"),
                new StudentImportError(3, "row", "Expected 7 columns"),
                new StudentImportError(4, "email", "Duplicate email in CSV"),
                new StudentImportError(5, "rollNo", "Duplicate roll number in CSV")), result.errors());
    }

    @Test
    void detectsExistingAccountsAcrossRolesRollNumbersAndUnknownBranches() {
        users.save(User.createInvitedUser("Admin" + key + "@example.invalid", Role.TPO_ADMIN));
        User student = users.saveAndFlush(User.createInvitedUser(key + "@example.invalid", Role.STUDENT));
        db.update("""
                INSERT INTO students (user_id, roll_no, full_name, branch_id, batch_year, cgpa, backlogs)
                SELECT ?, ?, 'Existing Student', id, 2027, 8.50, 0 FROM branches WHERE code = ?
                """, student.getId(), "A" + key, code);

        var result = validate(row("admin", "A", "X" + code) + row("new", "a", code));
        assertEquals(List.of(
                new StudentImportError(2, "email", "Email already exists"),
                new StudentImportError(2, "rollNo", "Roll number already exists"),
                new StudentImportError(2, "branchCode", "Branch not found")), result.errors());
        assertEquals(1, result.rows().size());
        assertEquals(3, result.rows().getFirst().rowNumber());
        assertFalse(users.existsByEmailIgnoreCase("new" + key + "@example.invalid"));
    }

    @Test
    void handlesFilesWithOnlyParserErrors() {
        var result = validate("too,few\n");
        assertTrue(result.rows().isEmpty());
        assertEquals(1, result.errors().size());
    }
}
