package com.pdms.recruiter.controller;

import com.pdms.auth.service.JwtService;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class RecruiterControllerTest {
    private static final String URL = "/api/v1/recruiters";
    private final String key = UUID.randomUUID().toString();
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate db;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper mapper;
    @Autowired private EntityManager entities;
    private MockMvc mvc;
    private User admin;
    private User recruiter;
    private long company;
    private long other;
    private String token;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = account("admin", Role.TPO_ADMIN);
        recruiter = account("a", Role.COMPANY_RECRUITER);
        token = bearer(admin);
        company = newCompany("Alpha");
        other = newCompany("Beta");
    }

    private User account(String prefix, Role role) {
        return users.saveAndFlush(User.createInvitedUser(prefix + key + "@example.invalid", role));
    }

    private long newCompany(String prefix) {
        return db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id", Long.class, prefix + key);
    }

    private String bearer(User user) {
        return "Bearer " + jwt.generateToken(new TestingAuthenticationToken(
                user.getEmail(), null, "ROLE_" + user.getRole().name()));
    }

    private MockHttpServletRequestBuilder create(long userId, long companyId) {
        return post(URL).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(
                Map.of("userId", userId, "companyId", companyId, "designation", "  Hiring Lead  ")));
    }

    private MockHttpServletRequestBuilder update(long id, long companyId) {
        return put(URL + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("companyId", companyId)));
    }

    private long register(User user, long companyId) throws Exception {
        var result = mvc.perform(create(user.getId(), companyId).header("Authorization", token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(user.getEmail()))
                .andExpect(jsonPath("$.designation").value("Hiring Lead"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath())
                .andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    @Test
    void adminCanReadAndTransferUnassignedRecruiterWithoutChangingUser() throws Exception {
        long id = register(recruiter, company);
        entities.clear();
        mvc.perform(get(URL + "/" + id).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.companyName").value("Alpha" + key));
        mvc.perform(update(id, other).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.companyName").value("Beta" + key))
                .andExpect(jsonPath("$.designation").doesNotExist());
        entities.flush();
        assertEquals(java.util.List.of("RECRUITER_CREATED","RECRUITER_UPDATED"), db.queryForList("""
                SELECT action FROM audit_logs WHERE entity_type='RECRUITER' AND entity_id=? AND user_id=?
                AND NOT (details->'updated' ?? 'email') ORDER BY id
                """, String.class, id, admin.getId()));
        assertTrue(db.queryForObject("""
                SELECT user_id = ? AND company_id = ? AND designation IS NULL
                FROM recruiter_profiles WHERE id = ?
                """, Boolean.class, recruiter.getId(), other, id));
    }

    @Test
    void driveAssignmentPreventsTransferButAllowsDesignationChange() throws Exception {
        long id = register(recruiter, company);
        Long drive = db.queryForObject("""
                INSERT INTO drives(company_id, job_role, drive_type, batch_year, apply_2n_minus_1_rule,
                                   deadline, created_by_user_id)
                VALUES (?, 'Test', 'INTERNSHIP', 2028, false, now() + interval '1 day', ?) RETURNING id
                """, Long.class, company, admin.getId());
        db.update("INSERT INTO drive_recruiters(drive_id, recruiter_id, company_id) VALUES (?, ?, ?)",
                drive, id, company);
        mvc.perform(update(id, company).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.designation").doesNotExist());
        entities.flush();
        mvc.perform(update(id, other).header("Authorization", token))
                .andExpect(status().isConflict());
        assertEquals(company, db.queryForObject("SELECT company_id FROM recruiter_profiles WHERE id = ?",
                Long.class, id));
    }

    @Test
    void recruiterCanReadOnlyTheirOwnProfile() throws Exception {
        register(recruiter, company);
        long otherId = register(account("b", Role.COMPANY_RECRUITER), other);
        entities.clear();
        mvc.perform(get(URL + "/me").param("userId", admin.getId().toString())
                        .header("Authorization", bearer(recruiter)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(recruiter.getEmail()))
                .andExpect(jsonPath("$.companyName").value("Alpha" + key));
        mvc.perform(get(URL + "/" + otherId).header("Authorization", bearer(recruiter)))
                .andExpect(status().isForbidden());
    }

    @Test
    void detectsDuplicateUserEvenAcrossCompanies() throws Exception {
        register(recruiter, company);
        mvc.perform(create(recruiter.getId(), other).header("Authorization", token))
                .andExpect(status().isConflict());
        assertEquals(1, db.queryForObject("SELECT count(*) FROM recruiter_profiles WHERE user_id = ?",
                Integer.class, recruiter.getId()));
    }

    @Test
    void rejectsInactiveUser() throws Exception {
        db.update("UPDATE users SET is_active = false WHERE id = ?", recruiter.getId());
        entities.clear();
        mvc.perform(create(recruiter.getId(), company).header("Authorization", token))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "COMPANY_RECRUITER", mode = EnumSource.Mode.EXCLUDE)
    void rejectsOtherAccountTypesAndDeniesSelfService(Role role) throws Exception {
        User target = account("other", role);
        mvc.perform(get(URL + "/me").header("Authorization", bearer(target))).andExpect(status().isForbidden());
        mvc.perform(create(target.getId(), company).header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingResourcesReturnNotFound() throws Exception {
        mvc.perform(get(URL + "/me").header("Authorization", bearer(recruiter))).andExpect(status().isNotFound());
        mvc.perform(get(URL + "/0").header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(update(0, company).header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(create(Long.MAX_VALUE, company).header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(create(recruiter.getId(), Long.MAX_VALUE).header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void validatesBothBodiesAndListParameters() throws Exception {
        mvc.perform(create(0, -1).header("Authorization", token)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.userId").exists()).andExpect(jsonPath("$.errors.companyId").exists());
        String invalid = mapper.writeValueAsString(Map.of("designation", "x".repeat(121)));
        mvc.perform(put(URL + "/1").contentType(MediaType.APPLICATION_JSON).content(invalid)
                        .header("Authorization", token)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.designation").exists()).andExpect(jsonPath("$.errors.companyId").exists());
        mvc.perform(get(URL).header("Authorization", token).param("size", "101").param("page", "-1")
                        .param("sortBy", "user.passwordHash").param("direction", "bad").param("companyId", "0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.sortBy").exists())
                .andExpect(jsonPath("$.errors.direction").exists()).andExpect(jsonPath("$.errors.page").exists())
                .andExpect(jsonPath("$.errors.size").exists()).andExpect(jsonPath("$.errors.companyId").exists());
    }

    @Test
    void searchesEmailCompanyAndDesignationWithStablePagination() throws Exception {
        register(recruiter, company);
        User second = account("b", Role.COMPANY_RECRUITER);
        register(second, company);
        register(account("c", Role.COMPANY_RECRUITER), other);
        entities.clear();
        mvc.perform(get(URL).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20));
        mvc.perform(get(URL).header("Authorization", token).param("companyId", "" + company)
                        .param("search", " hIRing ").param("size", "1").param("page", "1")
                        .param("sortBy", "email").param("direction", "DESC"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].email").value(recruiter.getEmail()));
        mvc.perform(get(URL).header("Authorization", token).param("search", "alpha" + key)
                        .param("sortBy", "companyName")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(URL).header("Authorization", token).param("search", second.getEmail()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(URL).header("Authorization", token).param("companyId", "" + company).param("search", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void deniesOtherRolesAllAdminRoutes(Role role) throws Exception {
        String caller = bearer(account("other", role));
        mvc.perform(create(recruiter.getId(), company).header("Authorization", caller)).andExpect(status().isForbidden());
        mvc.perform(get(URL).header("Authorization", caller)).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/1").header("Authorization", caller)).andExpect(status().isForbidden());
        mvc.perform(update(1, company).header("Authorization", caller)).andExpect(status().isForbidden());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(create(recruiter.getId(), company)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
        mvc.perform(update(1, company)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL + "/me")).andExpect(status().isUnauthorized());
    }
}
