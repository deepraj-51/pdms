package com.pdms.student.controller;

import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class StudentAcademicsTest {
    private static final String URL = "/api/v1/students/{id}/academics";
    private final String roll = UUID.randomUUID().toString();
    private final String original = "A" + roll.substring(0, 8).toUpperCase();
    private final String destination = "B" + original.substring(1);
    private MockMvc mvc;
    private User admin;
    private long verifierId;
    private long id;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entities;
    @Autowired private UserRepository users;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = account("editor", Role.TPO_ADMIN);
        verifierId = account("verifier", Role.TPO_ADMIN).getId();
        User student = account("student", Role.STUDENT);
        entities.flush();
        jdbc.update("insert into branches (code, name) values (?, 'Old Branch'), (?, 'New Branch')",
                original, destination);
        id = jdbc.queryForObject("""
                insert into students (user_id, roll_no, full_name, branch_id, batch_year, cgpa,
                                      backlogs, is_verified, verified_by_user_id, verified_at)
                select ?, ?, 'Test Student', id, 2027, 8.50, 1, true, ?, '2025-01-01T00:00:00Z'
                from branches where code = ? returning id
                """, Long.class, student.getId(), roll, verifierId, original);
    }

    private User account(String prefix, Role role) {
        return users.save(User.createInvitedUser(prefix + roll + "@example.com", role));
    }

    private String update(String branch) {
        return """
                {"branchCode":"%s","batchYear":2028,"cgpa":9.25,"backlogs":0}
                """.formatted(branch);
    }

    private MockHttpServletRequestBuilder adminPut(long target, String body) {
        return put(URL, target).with(user(admin.getEmail()).roles("TPO_ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void inactiveOriginalMayBeRetained() throws Exception {
        jdbc.update("UPDATE branches SET active=false WHERE code=?", original);
        mvc.perform(adminPut(id, update(original))).andExpect(status().isOk())
                .andExpect(jsonPath("$.branchCode").value(original)).andExpect(jsonPath("$.cgpa").value(9.25));
    }

    @Test
    void cannotTransferToInactiveBranch() throws Exception {
        jdbc.update("UPDATE branches SET active=false WHERE code=?", destination);
        mvc.perform(adminPut(id, update(destination))).andExpect(status().isConflict());
        assertUnchanged();
    }

    private void assertUnchanged() {
        entities.flush();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from students s join branches b on s.branch_id = b.id
                where s.id = ? and b.code = ? and batch_year = 2027 and cgpa = 8.50 and backlogs = 1
                  and is_verified and verified_by_user_id = ? and verified_at = '2025-01-01T00:00:00Z'
                """, Integer.class, id, original, verifierId));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_type = 'STUDENT' and entity_id = ?
                """, Integer.class, id));
    }

    @Test
    void adminChangesAcademicsClearsVerificationAndRecordsBothSnapshots() throws Exception {
        mvc.perform(adminPut(id, update(destination)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rollNo").value(roll))
                .andExpect(jsonPath("$.branchCode").value(destination))
                .andExpect(jsonPath("$.batchYear").value(2028))
                .andExpect(jsonPath("$.cgpa").value(9.25))
                .andExpect(jsonPath("$.backlogs").value(0))
                .andExpect(jsonPath("$.verified").value(false));

        entities.flush();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from students s join branches b on s.branch_id = b.id
                where s.id = ? and b.code = ? and batch_year = 2028 and cgpa = 9.25 and backlogs = 0
                  and not is_verified and verified_by_user_id is null and verified_at is null
                """, Integer.class, id, destination));

        // queryForObject also fails if the update created duplicate audit entries.
        assertEquals(admin.getId(), jdbc.queryForObject("""
                select user_id from audit_logs where entity_type = 'STUDENT' and entity_id = ?
                  and action = 'STUDENT_ACADEMICS_UPDATED'
                """, Long.class, id));
        String expected = """
                {"previous":{"studentId":%d,"branchCode":"%s","batchYear":2027,"cgpa":8.50,
                             "backlogs":1,"verified":true,"verifiedByUserId":%d},
                 "updated":{"studentId":%d,"branchCode":"%s","batchYear":2028,"cgpa":9.25,
                            "backlogs":0,"verified":false,"verifiedByUserId":null,"verifiedAt":null}}
                """.formatted(id, original, verifierId, id, destination);
        assertEquals(true, jdbc.queryForObject("""
                select details @> cast(? as jsonb)
                       and (details #>> '{previous,verifiedAt}')::timestamptz = '2025-01-01T00:00:00Z'
                from audit_logs where entity_type = 'STUDENT' and entity_id = ?
                """, Boolean.class, expected, id));
    }

    @Test
    void equivalentValuesKeepVerificationAndSkipAudit() throws Exception {
        mvc.perform(adminPut(id, """
                {"branchCode":" %s ","batchYear":2027,"cgpa":8.5,"backlogs":1}
                """.formatted(original.toLowerCase())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));
        assertUnchanged();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", """
            {"branchCode":" ","batchYear":1999,"cgpa":10.01,"backlogs":-1}
            """, """
            {"branchCode":"ABCDEFGHIJKLMNOPQRSTU","batchYear":2201,"cgpa":8.555,"backlogs":-1}
            """})
    void invalidFieldsAreReportedTogether(String body) throws Exception {
        mvc.perform(adminPut(id, body)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.branchCode").exists())
                .andExpect(jsonPath("$.errors.batchYear").exists())
                .andExpect(jsonPath("$.errors.cgpa").exists())
                .andExpect(jsonPath("$.errors.backlogs").exists());
        assertUnchanged();
    }

    @Test
    void missingBranchReturns404() throws Exception {
        mvc.perform(adminPut(id, update("X" + original))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Branch not found"));
        assertUnchanged();
    }

    @Test
    void missingStudentReturns404() throws Exception {
        mvc.perform(adminPut(0, update(destination))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Student profile not found"));
        assertUnchanged();
    }

    @Test
    void anonymousUpdateIsUnauthorized() throws Exception {
        mvc.perform(put(URL, id).contentType(MediaType.APPLICATION_JSON).content(update(destination)))
                .andExpect(status().isUnauthorized());
        assertUnchanged();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void nonAdminUpdateIsForbidden(Role role) throws Exception {
        mvc.perform(put(URL, id).with(user("caller").roles(role.name()))
                        .contentType(MediaType.APPLICATION_JSON).content(update(destination)))
                .andExpect(status().isForbidden());
        assertUnchanged();
    }
}
