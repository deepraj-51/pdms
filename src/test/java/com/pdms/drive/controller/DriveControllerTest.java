package com.pdms.drive.controller;

import com.pdms.auth.service.JwtService;
import com.pdms.drive.dto.DriveRequest;
import com.pdms.drive.dto.DriveResponse;
import com.pdms.drive.entity.DriveType;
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
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class DriveControllerTest {
    private static final String URL = "/api/v1/drives";
    private final String key = UUID.randomUUID().toString();
    private final String code = "D" + key.substring(0, 8).toUpperCase(Locale.ROOT);
    private final Instant deadline = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate db;
    @Autowired private EntityManager entities;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper mapper;
    private MockMvc mvc;
    private User admin;
    private String token;
    private long company;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = account(Role.TPO_ADMIN);
        token = bearer(admin);
        company = company("Alpha");
        db.update("INSERT INTO branches(code,name) VALUES (?, 'One'), (?, 'Two')", code, code + "B");
    }

    private User account(Role role) {
        return users.saveAndFlush(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", role));
    }

    private String bearer(User user) {
        return "Bearer " + jwt.generateToken(new TestingAuthenticationToken(
                user.getEmail(), null, "ROLE_" + user.getRole().name()));
    }

    private long company(String name) {
        return db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id", Long.class, name + key);
    }

    private long recruiter(long companyId) {
        return db.queryForObject("INSERT INTO recruiter_profiles(user_id,company_id) VALUES (?,?) RETURNING id",
                Long.class, account(Role.COMPANY_RECRUITER).getId(), companyId);
    }

    private DriveRequest draft(String title) {
        return new DriveRequest(company, title, DriveType.FULL_TIME, new BigDecimal("8.50"), (short) 2028,
                new BigDecimal("7.00"), 1, true, deadline, List.of(code.toLowerCase(Locale.ROOT)));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    @Test
    void inactiveBranchCannotJoinNewDrive() throws Exception {
        db.update("UPDATE branches SET active=false WHERE code=?", code);
        mvc.perform(json(post(URL), draft("Test")).header("Authorization", token))
                .andExpect(status().isConflict());
    }

    @Test
    void existingDraftCanKeepInactiveBranch() throws Exception {
        long id = create("Original");
        db.update("UPDATE branches SET active=false WHERE code=?", code);
        entities.clear();
        mvc.perform(json(put(URL + "/" + id), draft("Updated")).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.branchCodes[0]").value(code));
    }

    private long create(String title) throws Exception {
        var result = mvc.perform(json(post(URL), draft(title)).header("Authorization", token))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.acceptingApplications").value(false))
                .andExpect(jsonPath("$.branchCodes[0]").value(code))
                .andExpect(jsonPath("$.apply2nMinus1Rule").value(true))
                .andExpect(jsonPath("$.createdAt").exists()).andReturn();
        var response = mapper.readValue(result.getResponse().getContentAsByteArray(), DriveResponse.class);
        assertEquals(admin.getId(), response.createdByUserId());
        entities.clear();
        return response.id();
    }

    private MockHttpServletRequestBuilder transition(long id, String state) {
        return json(put(URL + "/" + id + "/status"), Map.of("status", state)).header("Authorization", token);
    }

    private MockHttpServletRequestBuilder assign(long id, Long... ids) {
        return json(put(URL + "/" + id + "/recruiters"), Map.of("recruiterIds", ids)).header("Authorization", token);
    }

    private int audits(long id) {
        return db.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type='DRIVE' AND entity_id=?",
                Integer.class, id);
    }

    @Test
    void draftEditReplacesBranchesAndPersistsAuditOnlyOnChange() throws Exception {
        long id = create("Engineer");
        var edit = new DriveRequest(company, " Intern ", DriveType.INTERNSHIP, null, (short) 2029,
                BigDecimal.ZERO, 0, false, deadline, List.of(code + "B"));
        token = bearer(account(Role.TPO_ADMIN));
        for (int i = 0; i < 2; i++) {
            mvc.perform(json(put(URL + "/" + id), edit).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.jobRole").value("Intern"))
                    .andExpect(jsonPath("$.ctcLpa").doesNotExist());
            entities.clear();
        }
        mvc.perform(get(URL + "/" + id).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.branchCodes.length()").value(1))
                .andExpect(jsonPath("$.branchCodes[0]").value(code + "B"));
        assertEquals(2, audits(id));
        assertTrue(db.queryForObject("""
                SELECT a.user_id = d.updated_by_user_id AND d.created_by_user_id <> a.user_id
                   AND a.details #>> '{previous,jobRole}' = 'Engineer'
                   AND a.details #>> '{updated,jobRole}' = 'Intern'
                FROM drives d JOIN audit_logs a ON d.id=a.entity_id
                WHERE a.entity_type='DRIVE' AND d.id=? AND a.action='DRIVE_UPDATED'
                """, Boolean.class, id));
    }

    @Test
    void publishesOnceThenClosesAndCompletes() throws Exception {
        long id = create("Engineer");
        for (int i = 0; i < 2; i++) {
            mvc.perform(transition(id, "OPEN")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.acceptingApplications").value(true))
                    .andExpect(jsonPath("$.publishedAt").exists());
            entities.clear();
        }
        assertEquals(2, audits(id));
        mvc.perform(transition(id, "CLOSED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptingApplications").value(false));
        mvc.perform(transition(id, "COMPLETED")).andExpect(status().isOk());
        mvc.perform(transition(id, "CANCELLED")).andExpect(status().isConflict());
        assertEquals(4, audits(id));
    }

    @Test
    void cannotEditPublishedCriteria() throws Exception {
        long id = create("Engineer");
        mvc.perform(transition(id, "OPEN")).andExpect(status().isOk());
        mvc.perform(json(put(URL + "/" + id), draft("Changed")).header("Authorization", token))
                .andExpect(status().isConflict());
        assertEquals("Engineer", db.queryForObject("SELECT job_role FROM drives WHERE id=?", String.class, id));
    }

    @Test
    void cannotSkipPublication() throws Exception {
        mvc.perform(transition(create("Engineer"), "COMPLETED")).andExpect(status().isConflict());
    }

    @Test
    void cancellationIsTerminal() throws Exception {
        long id = create("Engineer");
        mvc.perform(transition(id, "CANCELLED")).andExpect(status().isOk());
        mvc.perform(transition(id, "OPEN")).andExpect(status().isConflict());
    }

    @Test
    void expiredDraftCannotOpen() throws Exception {
        long id = create("Engineer");
        db.update("UPDATE drives SET deadline=now()-interval '1 day' WHERE id=?", id);
        mvc.perform(transition(id, "OPEN")).andExpect(status().isConflict());
    }

    @Test
    void elapsedDeadlineStopsIntakeWithoutChangingStoredStatus() throws Exception {
        long id = create("Engineer");
        mvc.perform(transition(id, "OPEN")).andExpect(status().isOk());
        entities.clear();
        db.update("UPDATE drives SET deadline=now()-interval '1 day' WHERE id=?", id);
        mvc.perform(get(URL + "/" + id).header("Authorization", token))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.acceptingApplications").value(false));
    }

    @Test
    void assignmentReplacementPreservesExistingLinksAndSupportsRemoval() throws Exception {
        long id = create("Engineer");
        long first = recruiter(company);
        long second = recruiter(company);
        mvc.perform(assign(id, first)).andExpect(status().isOk());
        mvc.perform(assign(id, second, first)).andExpect(status().isOk());
        mvc.perform(assign(id, first, second)).andExpect(status().isOk());
        assertEquals(3, audits(id));
        mvc.perform(assign(id, second)).andExpect(status().isOk())
                .andExpect(jsonPath("$.recruiterIds.length()").value(1));
        mvc.perform(assign(id)).andExpect(status().isOk()).andExpect(jsonPath("$.recruiterIds").isEmpty());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM drive_recruiters WHERE drive_id=?", Integer.class, id));
    }

    @Test
    void wrongCompanyCannotReplaceValidRecruiter() throws Exception {
        long id = create("Engineer");
        long original = recruiter(company);
        mvc.perform(assign(id, original)).andExpect(status().isOk());
        mvc.perform(assign(id, recruiter(company("Beta")))).andExpect(status().isBadRequest());
        assertEquals(original, db.queryForObject("SELECT recruiter_id FROM drive_recruiters WHERE drive_id=?",
                Long.class, id));
    }

    @Test
    void blocksCompanyChangeWhileAssigned() throws Exception {
        long id = create("Engineer");
        mvc.perform(assign(id, recruiter(company))).andExpect(status().isOk());
        company = company("Beta");
        mvc.perform(json(put(URL + "/" + id), draft("Engineer")).header("Authorization", token))
                .andExpect(status().isConflict());
    }

    @Test
    void filtersAndSortsWithoutDuplicatingDrives() throws Exception {
        create("Alpha engineer");
        long id = create("Beta engineer");
        mvc.perform(transition(id, "OPEN")).andExpect(status().isOk());
        mvc.perform(get(URL).header("Authorization", token).param("companyId", "" + company)
                        .param("search", "ENGINEER").param("batchYear", "2028").param("driveType", "FULL_TIME")
                        .param("branchCode", code).param("sortBy", "jobRole").param("direction", "desc").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].jobRole").value("Beta engineer"));
        mvc.perform(get(URL).header("Authorization", token).param("search", key).param("status", "OPEN")
                        .param("sortBy", "companyName"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void branchFilterStillReturnsEveryEligibleBranch() throws Exception {
        var request = new DriveRequest(company, "Graduate", DriveType.INTERN_PLUS_FTE, BigDecimal.TEN,
                (short) 2028, BigDecimal.ZERO, 2, true, deadline, List.of(code, code + "B"));
        mvc.perform(json(post(URL), request).header("Authorization", token)).andExpect(status().isCreated());
        entities.clear();
        mvc.perform(get(URL).header("Authorization", token).param("branchCode", code + "B"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].branchCodes.length()").value(2));
    }

    @Test
    void rejectsUnknownCompanyAndInvalidBranchSets() throws Exception {
        var body = (tools.jackson.databind.node.ObjectNode) mapper.valueToTree(draft("Test"));
        body.putArray("branchCodes").add(code).add(code.toLowerCase(Locale.ROOT));
        mvc.perform(json(post(URL), body).header("Authorization", token)).andExpect(status().isBadRequest());
        body.putArray("branchCodes").add(code + "X");
        mvc.perform(json(post(URL), body).header("Authorization", token)).andExpect(status().isNotFound());
        body.putArray("branchCodes").add(code);
        body.put("companyId", Long.MAX_VALUE);
        mvc.perform(json(post(URL), body).header("Authorization", token)).andExpect(status().isNotFound());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM drives WHERE created_by_user_id=?",
                Integer.class, admin.getId()));
    }

    @Test
    void invalidRecruiterListsLeaveOnlyCreationAudit() throws Exception {
        long id = create("Engineer");
        long profile = recruiter(company);
        mvc.perform(assign(id, profile, profile)).andExpect(status().isBadRequest());
        mvc.perform(assign(id, Long.MAX_VALUE)).andExpect(status().isNotFound());
        assertEquals(1, audits(id));
    }

    @Test
    void cannotAssignInactiveRecruiter() throws Exception {
        long id = create("Engineer");
        long profile = recruiter(company);
        db.update("UPDATE users SET is_active=false WHERE id=(SELECT user_id FROM recruiter_profiles WHERE id=?)", profile);
        entities.clear();
        mvc.perform(assign(id, profile)).andExpect(status().isConflict());
        assertEquals(1, audits(id));
    }

    @Test
    void cannotChangeAssignmentsAfterCancellation() throws Exception {
        long id = create("Engineer");
        mvc.perform(transition(id, "CANCELLED")).andExpect(status().isOk());
        mvc.perform(assign(id, recruiter(company))).andExpect(status().isConflict());
        assertEquals(2, audits(id));
    }

    @Test
    void validatesQueryParametersAndMissingId() throws Exception {
        mvc.perform(get(URL).header("Authorization", token).param("sortBy", "actor").param("size", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(URL + "/0").header("Authorization", token)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"INTERNSHIP", "FULL_TIME", "INTERN_PLUS_FTE"})
    void validatesPackageForEachType(String type) throws Exception {
        var body = (tools.jackson.databind.node.ObjectNode) mapper.valueToTree(draft("Test"));
        body.put("driveType", type);
        if (!type.equals("INTERNSHIP")) {
            body.remove("ctcLpa");
        }
        mvc.perform(json(post(URL), body).header("Authorization", token)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidCriteriaAndDeadline() throws Exception {
        var invalid = new DriveRequest(company, " ", DriveType.FULL_TIME, BigDecimal.ZERO, (short) 1999,
                new BigDecimal("10.01"), -1, true, Instant.EPOCH, List.of());
        mvc.perform(json(post(URL), invalid).header("Authorization", token)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.deadline").exists()).andExpect(jsonPath("$.errors.branchCodes").exists())
                .andExpect(jsonPath("$.errors.minCgpa").exists()).andExpect(jsonPath("$.errors.maxBacklogs").exists())
                .andExpect(jsonPath("$.errors.jobRole").exists()).andExpect(jsonPath("$.errors.ctcLpa").exists());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(json(post(URL), draft("Test"))).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void nonAdminsCannotManageDrives(Role role) throws Exception {
        String denied = bearer(account(role));
        mvc.perform(get(URL).header("Authorization", denied)).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/1").header("Authorization", denied)).andExpect(status().isForbidden());
        mvc.perform(json(post(URL), draft("Test")).header("Authorization", denied)).andExpect(status().isForbidden());
        mvc.perform(json(put(URL + "/1"), draft("Test")).header("Authorization", denied)).andExpect(status().isForbidden());
        mvc.perform(json(put(URL + "/1/status"), Map.of("status", "OPEN"))
                .header("Authorization", denied)).andExpect(status().isForbidden());
        mvc.perform(json(put(URL + "/1/recruiters"), Map.of("recruiterIds", List.of()))
                .header("Authorization", denied)).andExpect(status().isForbidden());
    }
}
