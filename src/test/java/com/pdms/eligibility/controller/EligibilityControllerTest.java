package com.pdms.eligibility.controller;

import com.pdms.auth.service.JwtService;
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

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class EligibilityControllerTest {
    private static final String LIST = "/api/v1/students/me/drives";
    private static final String MINE = LIST + "/{drive}/eligibility";
    private static final String ADMIN = "/api/v1/drives/{drive}/students/{student}/eligibility";
    private final String key = UUID.randomUUID().toString();
    private final String code = "E" + key.substring(0, 8).toUpperCase(Locale.ROOT);
    @Autowired private JdbcTemplate db;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;
    @Autowired private EntityManager entities;
    private MockMvc mvc;
    private User admin;
    private String adminToken;
    private String studentToken;
    private long student;
    private long branch;
    private long company;

    private User user(Role role) {
        return users.saveAndFlush(User.createInvitedUser(UUID.randomUUID() + "@example.invalid", role));
    }

    private String token(User user) {
        return "Bearer " + jwt.generateToken(new TestingAuthenticationToken(
                user.getEmail(), null, "ROLE_" + user.getRole().name()));
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = user(Role.TPO_ADMIN);
        adminToken = token(admin);
        User account = user(Role.STUDENT);
        studentToken = token(account);
        company = db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id", Long.class, "Lab" + key);
        branch = db.queryForObject("INSERT INTO branches(code,name) VALUES (?, 'Test') RETURNING id", Long.class, code);
        student = db.queryForObject("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs,
                                     is_verified,verified_by_user_id,verified_at)
                VALUES (?,?,'Test',?,2028,7.50,1,true,?,now()) RETURNING id
                """, Long.class, account.getId(), key, branch, admin.getId());
    }

    private long drive(String title, String status, String ctc) {
        Long id = db.queryForObject("""
                INSERT INTO drives(company_id,job_role,drive_type,ctc_lpa,batch_year,min_cgpa,max_backlogs,
                                   apply_2n_minus_1_rule,deadline,status,created_by_user_id,published_at)
                VALUES (?,?, 'FULL_TIME',?,2028,7.50,1,true,now()+interval '1 day',?,?,
                        CASE WHEN ? THEN now() END) RETURNING id
                """, Long.class, company, title, new BigDecimal(ctc), status, admin.getId(),
                !status.equals("DRAFT") && !status.equals("CANCELLED"));
        db.update("INSERT INTO drive_branches(drive_id,branch_id) VALUES (?,?)", id, branch);
        return id;
    }

    private void offer(String type, String status, BigDecimal ctc) {
        long previous = drive("Previous", "COMPLETED", "4");
        Long application = db.queryForObject("""
                INSERT INTO applications(student_id,drive_id,status) VALUES (?,?,'SELECTED') RETURNING id
                """, Long.class, student, previous);
        db.update("""
                INSERT INTO offers(application_id,offer_type,ctc_lpa,status,created_by_user_id,offered_at,
                                   response_deadline,responded_at,expired_at)
                VALUES (?,?,?,?,?,now()-interval '2 days',
                        CASE WHEN ? THEN now()-interval '1 day' ELSE now()+interval '1 day' END,
                        CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END)
                """, application, type, ctc, status, admin.getId(), status.equals("EXPIRED"),
                status.equals("ACCEPTED") || status.equals("DECLINED"), status.equals("EXPIRED"));
    }

    private MockHttpServletRequestBuilder mine(long id) {
        return get(MINE, id).header("Authorization", studentToken);
    }

    private MockHttpServletRequestBuilder list() {
        return get(LIST).header("Authorization", studentToken).param("search", key.toUpperCase(Locale.ROOT));
    }

    @Test
    void studentAndAdminSeeSameDecisionWithoutPrivateFields() throws Exception {
        long id = drive("Engineer", "OPEN", "8");
        var response = mvc.perform(mine(id).param("studentId", "0")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true)).andExpect(jsonPath("$.reasons").isEmpty())
                .andExpect(jsonPath("$.studentId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.highestOfferLpa").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get(ADMIN, id, student).header("Authorization", adminToken))
                .andExpect(status().isOk()).andExpect(content().json(response));
    }

    @Test
    void academicUpdateImmediatelyResetsEligibility() throws Exception {
        long id = drive("Engineer", "OPEN", "8");
        mvc.perform(mine(id)).andExpect(jsonPath("$.eligible").value(true));
        mvc.perform(put("/api/v1/students/{id}/academics", student).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"branchCode":"%s","batchYear":2028,"cgpa":7.49,"backlogs":2}
                                """.formatted(code))).andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(mine(id)).andExpect(status().isOk()).andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reasons[0].code").value("STUDENT_NOT_VERIFIED"))
                .andExpect(jsonPath("$.reasons[1].code").value("CGPA_BELOW_MINIMUM"))
                .andExpect(jsonPath("$.reasons[2].code").value("BACKLOG_LIMIT_EXCEEDED"));
    }

    @Test
    void studentIdentityComesFromJwtEvenIfAnotherIdIsSupplied() throws Exception {
        User other = user(Role.STUDENT);
        Long otherId = db.queryForObject("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs)
                VALUES (?,?,'Other',?,2028,7.50,1) RETURNING id
                """, Long.class, other.getId(), UUID.randomUUID().toString(), branch);
        long id = drive("Engineer", "OPEN", "8");
        mvc.perform(get(MINE, id).param("studentId", Long.toString(student)).header("Authorization", token(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reasons[0].code").value("STUDENT_NOT_VERIFIED"));
        mvc.perform(mine(id).param("studentId", otherId.toString())).andExpect(jsonPath("$.eligible").value(true));
        mvc.perform(get(LIST).header("Authorization", studentToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OFFERED", "ACCEPTED", "DECLINED", "EXPIRED"})
    void allOfferStatusesCountAndTheDriveCanDisableThePolicy(String status) throws Exception {
        offer("FULL_TIME", status, new BigDecimal("4.00"));
        long id = drive("Engineer", "OPEN", "7.00");
        mvc.perform(mine(id)).andExpect(jsonPath("$.reasons[0].code").value("PLACEMENT_POLICY_FAILED"));
        db.update("UPDATE drives SET apply_2n_minus_1_rule=false WHERE id=?", id);
        mvc.perform(mine(id)).andExpect(jsonPath("$.eligible").value(true));
    }

    @Test
    void highestDeclinedOfferCountsEvenWithSmallerAcceptedOffer() throws Exception {
        offer("INTERNSHIP", "ACCEPTED", null);
        long equal = drive("Equal", "OPEN", "11");
        mvc.perform(mine(equal)).andExpect(jsonPath("$.eligible").value(true));
        offer("FULL_TIME", "ACCEPTED", new BigDecimal("4.00"));
        offer("INTERN_PLUS_FTE", "DECLINED", new BigDecimal("6.00"));
        offer("FULL_TIME", "OFFERED", new BigDecimal("5.00"));
        mvc.perform(mine(equal)).andExpect(jsonPath("$.reasons[0].code").value("PLACEMENT_POLICY_FAILED"));
        mvc.perform(mine(drive("Higher", "OPEN", "11.01"))).andExpect(jsonPath("$.eligible").value(true));
        mvc.perform(list().param("eligible", "false")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].jobRole").value("Equal"));
    }

    @Test
    void applicationIsScopedToDriveAndWithdrawalRechecksOtherRules() throws Exception {
        long id = drive("A", "OPEN", "8");
        drive("B", "OPEN", "8");
        db.update("INSERT INTO applications(student_id,drive_id) VALUES (?,?)", student, id);
        mvc.perform(mine(id)).andExpect(jsonPath("$.reasons[0].code").value("ALREADY_APPLIED"));
        mvc.perform(list().param("eligible", "true")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].jobRole").value("B"));
        db.update("UPDATE applications SET status='WITHDRAWN', withdrawn_at=now() WHERE drive_id=?", id);
        mvc.perform(mine(id)).andExpect(jsonPath("$.eligible").value(true));
        db.update("UPDATE drives SET batch_year=2027 WHERE id=?", id);
        mvc.perform(mine(id)).andExpect(jsonPath("$.reasons[0].code").value("BATCH_MISMATCH"));
        assertEquals(1, db.queryForObject("SELECT count(*) FROM applications WHERE drive_id=?", Integer.class, id));
    }

    @Test
    void filtersBeforePaginationAndMaintainsStableTotals() throws Exception {
        long first = drive("A", "OPEN", "8");
        db.update("DELETE FROM drive_branches WHERE drive_id=?", first);
        drive("B", "OPEN", "8");
        drive("C", "OPEN", "8");
        drive("D", "CLOSED", "8");
        drive("E", "DRAFT", "8");
        long expired = drive("F", "OPEN", "8");
        db.update("UPDATE drives SET deadline=now()-interval '1 hour' WHERE id=?", expired);
        mvc.perform(list().param("size", "1").param("sortBy", "jobRole").param("direction", "DESC"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].jobRole").value("C"));
        mvc.perform(list().param("eligible", "true").param("size", "1"))
                .andExpect(jsonPath("$.content[0].jobRole").value("B")).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(list().param("eligible", "true").param("size", "1").param("page", "1"))
                .andExpect(jsonPath("$.content[0].jobRole").value("C")).andExpect(jsonPath("$.last").value(true));
        mvc.perform(list().param("eligible", "false")).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].reasons[0].code").value("BRANCH_NOT_ELIGIBLE"));
        mvc.perform(list().param("eligible", "true").param("page", "2").param("size", "1"))
                .andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(mine(expired)).andExpect(jsonPath("$.reasons[0].code").value("DEADLINE_PASSED"));
    }

    @Test
    void hiddenAndMissingRecords() throws Exception {
        for (String state : new String[]{"DRAFT", "CANCELLED"}) {
            long hidden = drive(state, state, "8");
            mvc.perform(mine(hidden)).andExpect(status().isNotFound());
            mvc.perform(get(ADMIN, hidden, student).header("Authorization", adminToken))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.reasons[0].code").value("DRIVE_NOT_OPEN"));
        }
        long closed = drive("Closed", "CLOSED", "8");
        mvc.perform(mine(closed)).andExpect(jsonPath("$.reasons[0].code").value("DRIVE_NOT_OPEN"));
        mvc.perform(mine(0)).andExpect(status().isNotFound());
        mvc.perform(get(ADMIN, closed, 0).header("Authorization", adminToken)).andExpect(status().isNotFound());
        mvc.perform(get(LIST).header("Authorization", token(user(Role.STUDENT)))).andExpect(status().isNotFound());
    }

    @Test
    void validatesQueryAndTreatsWildcardCharactersLiterally() throws Exception {
        mvc.perform(list().param("size", "101").param("page", "-1").param("eligible", "invalid")
                        .param("sortBy", "id desc").param("direction", "bad"))
                .andExpect(status().isBadRequest());
        drive("A", "OPEN", "8");
        mvc.perform(get(LIST).param("search", key + "%").header("Authorization", studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void anonymousRequestsDenied() throws Exception {
        mvc.perform(get(LIST)).andExpect(status().isUnauthorized());
        mvc.perform(get(MINE, 1)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN, 1, student)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void roleRestrictions(Role role) throws Exception {
        String caller = token(user(role));
        if (role != Role.STUDENT) {
            mvc.perform(get(LIST).header("Authorization", caller)).andExpect(status().isForbidden());
            mvc.perform(get(MINE, 1).header("Authorization", caller)).andExpect(status().isForbidden());
        }
        if (role != Role.TPO_ADMIN) {
            mvc.perform(get(ADMIN, 1, student).header("Authorization", caller)).andExpect(status().isForbidden());
        }
    }
}
