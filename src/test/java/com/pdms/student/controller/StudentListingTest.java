package com.pdms.student.controller;

import com.pdms.user.entity.Role;
import com.pdms.user.entity.User;
import com.pdms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.Locale;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class StudentListingTest {
    private static final String URL = "/api/v1/students";
    // Unique codes isolate the assertions from existing students in the local database.
    private final String prefix = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    private final String branch = prefix + "A";
    private final String otherBranch = prefix + "B";

    @Autowired private JdbcTemplate db;
    @Autowired private UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private MockHttpServletRequestBuilder adminGet() {
        return get(URL).with(user("admin").roles("TPO_ADMIN"));
    }

    @Test
    void anonymousCallerNeedsAuthentication() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void rejectsNonAdmins(Role role) throws Exception {
        mvc.perform(get(URL).with(user("caller").roles(role.name())))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "page,abc", "size,0", "size,101", "batchYear,1999",
            "batchYear,2201", "verified,maybe", "sortBy,user.email", "direction,down"})
    void rejectsInvalidQueryParameter(String field, String value) throws Exception {
        mvc.perform(adminGet().param(field, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    private Long account(Role role) {
        return users.save(User.createInvitedUser(UUID.randomUUID() + "@example.com", role)).getId();
    }

    private void addStudent(String suffix, String name, String code, int year, int cgpa, Long verifier) {
        db.update("""
                INSERT INTO students (user_id, roll_no, full_name, branch_id, batch_year, cgpa,
                                      is_verified, verified_by_user_id, verified_at)
                SELECT ?, ?, ?, id, ?, ?, ?, ?, CASE WHEN ? THEN CURRENT_TIMESTAMP END
                FROM branches WHERE code = ?
                """, account(Role.STUDENT), prefix + suffix, name, year, cgpa,
                verifier != null, verifier, verifier != null, code);
    }

    private void seedStudents() {
        db.update("INSERT INTO branches (code, name) VALUES (?, 'Test A'), (?, 'Test B')",
                branch, otherBranch);
        addStudent("X001_%", "Zara", branch, 2027, 8, null);
        addStudent("X002", "Amit", branch, 2028, 8, null);
        addStudent("X003", "Zara", branch, 2027, 9, account(Role.TPO_ADMIN));
        addStudent("X004", "Zara", otherBranch, 2027, 7, null);
        db.update("UPDATE students SET backlogs = 2 WHERE roll_no = ?", prefix + "X002");
    }

    @Test
    void defaultsToFirstPageInIdOrderWithBothVerificationStates() throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("branchCode", " " + branch.toLowerCase(Locale.ROOT) + " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.last").value(true))
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X001_%", prefix + "X002", prefix + "X003")))
                .andExpect(jsonPath("$.content[0].branchName").value("Test A"))
                .andExpect(jsonPath("$.content[0].user").doesNotExist());
    }

    @Test
    void matchesPartialNameIgnoringCaseAndAppliesBranchAndVerification() throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("search", " aR ").param("branchCode", branch)
                        .param("verified", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X001_%")));
    }

    @Test
    void matchesPartialRollNumberIgnoringCase() throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("search", "x001").param("branchCode", branch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X001_%")));
    }

    @Test
    void treatsSearchWildcardsAsLiteralText() throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("search", "_%").param("branchCode", branch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X001_%")));
    }

    @ParameterizedTest
    @CsvSource({"2027,false,X001_%", "2028,false,X002", "2027,true,X003"})
    void combinesBatchAndVerification(String year, String verified, String suffix) throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("branchCode", branch).param("batchYear", year)
                        .param("verified", verified))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + suffix)));
    }

    @Test
    void noMatchesReturnAnEmptyPage() throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("branchCode", branch).param("batchYear", "2028")
                        .param("verified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.last").value(true));
    }

    @ParameterizedTest
    @CsvSource({"fullName,asc,X002,X001_%,X003", "batchYear,DESC,X002,X001_%,X003",
            "cgpa,asc,X001_%,X002,X003", "id,desc,X003,X002,X001_%",
            "rollNo,desc,X003,X002,X001_%", "backlogs,desc,X002,X001_%,X003"})
    void ordersByRequestedFieldThenId(String field, String direction, String first,
                                     String second, String third) throws Exception {
        seedStudents();
        mvc.perform(adminGet().param("branchCode", branch).param("sortBy", field)
                        .param("direction", direction))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + first, prefix + second, prefix + third)));
    }

    private MockHttpServletRequestBuilder page(int index) {
        return adminGet().param("branchCode", branch).param("sortBy", "cgpa")
                .param("direction", "desc").param("size", "2").param("page", Integer.toString(index));
    }

    @Test
    void tiedScoresAcrossPagesHaveStableOrderAndFilteredTotals() throws Exception {
        seedStudents();
        mvc.perform(page(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X003", prefix + "X001_%")))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));
        mvc.perform(page(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].rollNo", contains(prefix + "X002")))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.last").value(true));
    }
}
