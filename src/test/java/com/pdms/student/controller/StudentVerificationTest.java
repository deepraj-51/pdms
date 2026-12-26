package com.pdms.student.controller;

import com.pdms.student.dto.AdminStudentResponse;
import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class StudentVerificationTest {
    private static final String URL = "/api/v1/students/{id}/verification";
    private MockMvc mvc;
    private User admin;
    private long id;

    @Autowired private UserRepository users;
    @Autowired private EntityManager entities;
    @Autowired private JdbcTemplate db;
    @Autowired private ObjectMapper mapper;

    private User account(Role role) {
        return users.save(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", role));
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = account(Role.TPO_ADMIN);
        User student = account(Role.STUDENT);
        entities.flush();
        String roll = UUID.randomUUID().toString();
        Long branch = db.queryForObject("INSERT INTO branches (code, name) VALUES (?, 'Test') RETURNING id",
                Long.class, "V" + roll.substring(0, 8).toUpperCase(Locale.ROOT));
        id = db.queryForObject("""
                INSERT INTO students (user_id, roll_no, full_name, branch_id, batch_year, cgpa, backlogs)
                VALUES (?, ?, 'Test Student', ?, 2027, 8.50, 1) RETURNING id
                """, Long.class, student.getId(), roll, branch);
    }

    private Instant verifyAs(User verifier) throws Exception {
        var result = mvc.perform(put(URL, id).with(user(verifier.getEmail()).roles("TPO_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.verifiedAt").exists())
                .andReturn();
        AdminStudentResponse response = mapper.readValue(result.getResponse().getContentAsByteArray(),
                AdminStudentResponse.class);
        assertEquals(id, response.id());
        entities.flush();
        entities.clear(); // A repeat request must reload the student from PostgreSQL.
        return response.verifiedAt();
    }

    private int verificationCount() {
        return db.queryForObject("""
                SELECT count(*) FROM audit_logs WHERE entity_type = 'STUDENT'
                  AND entity_id = ? AND action = 'STUDENT_VERIFIED'
                """, Integer.class, id);
    }

    private void assertVerifiedByOriginalAdmin(Instant time) {
        assertEquals(1, verificationCount());
        assertEquals(time, db.queryForObject("""
                SELECT verified_at FROM students
                WHERE id = ? AND is_verified AND verified_by_user_id = ?
                """, (rs, row) -> rs.getTimestamp(1).toInstant(), id, admin.getId()));
        assertEquals(time, db.queryForObject("""
                SELECT (details ->> 'verifiedAt')::timestamptz FROM audit_logs
                WHERE entity_type = 'STUDENT' AND entity_id = ? AND action = 'STUDENT_VERIFIED'
                  AND user_id = ? AND (details ->> 'verifiedByUserId')::bigint = ?
                """, (rs, row) -> rs.getTimestamp(1).toInstant(), id, admin.getId(), admin.getId()));
    }

    private void assertUnverified() {
        entities.flush();
        assertTrue(db.queryForObject("""
                SELECT NOT is_verified AND verified_by_user_id IS NULL AND verified_at IS NULL
                FROM students WHERE id = ?
                """, Boolean.class, id));
        assertEquals(0, verificationCount());
    }

    @Test
    void adminVerificationMatchesStudentAndAuditRecord() throws Exception {
        Instant time = verifyAs(admin);
        assertVerifiedByOriginalAdmin(time);
    }

    @Test
    void repeatRequestsPreserveFirstVerifierAndTimestampWithoutDuplicateAudit() throws Exception {
        Instant first = verifyAs(admin);
        assertEquals(first, verifyAs(admin));
        assertEquals(first, verifyAs(account(Role.TPO_ADMIN)));
        assertVerifiedByOriginalAdmin(first);
    }

    @Test
    void anonymousCallerCannotVerify() throws Exception {
        mvc.perform(put(URL, id)).andExpect(status().isUnauthorized());
        assertUnverified();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void nonAdminsCannotVerify(Role role) throws Exception {
        // A valid admin email isolates the authorization check on the request role.
        mvc.perform(put(URL, id).with(user(admin.getEmail()).roles(role.name())))
                .andExpect(status().isForbidden());
        assertUnverified();
    }

    @Test
    void adminAuthorityCannotOverrideAnInactiveAccount() throws Exception {
        db.update("UPDATE users SET is_active = false WHERE id = ?", admin.getId());
        entities.clear();
        mvc.perform(put(URL, id).with(user(admin.getEmail()).roles("TPO_ADMIN")))
                .andExpect(status().isForbidden());
        assertUnverified();
    }

    @Test
    void missingStudentReturnsNotFound() throws Exception {
        mvc.perform(put(URL, 0).with(user(admin.getEmail()).roles("TPO_ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Student profile not found"));
    }
}
