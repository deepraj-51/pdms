package com.pdms.student.controller;

import com.pdms.student.repository.StudentRepository;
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
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class StudentControllerTest {

    private static final String URL = "/api/v1/students";
    private final String roll = UUID.randomUUID().toString();
    private final String code = "T" + roll.substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    private final String email = roll + "@example.com";
    private MockMvc mvc;

    @Autowired private UserRepository users;
    @Autowired private StudentRepository students;
    @Autowired private EntityManager entityManager;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void cannotRegisterInInactiveBranch() throws Exception {
        var target = users.save(User.createInvitedUser(email, Role.STUDENT));
        entityManager.createNativeQuery("INSERT INTO branches(code,name,active) VALUES (:code,'Old',false)")
                .setParameter("code", code).executeUpdate();
        mvc.perform(adminPost(profile(target.getId(), "8.00"))).andExpect(status().isConflict());
        assertFalse(students.existsByUser_Id(target.getId()));
    }

    private String profile(long userId, String cgpa) {
        return """
                {"userId":%d,"rollNo":"%s","fullName":"Test Student","branchCode":"%s",
                 "batchYear":2027,"cgpa":%s,"backlogs":0}
                """.formatted(userId, roll, code, cgpa);
    }

    private MockHttpServletRequestBuilder adminPost(String json) {
        return post(URL).with(user("admin").roles("TPO_ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void adminReadsStudentByProfileId() throws Exception {
        User target = users.save(User.createInvitedUser(email, Role.STUDENT));
        entityManager.createNativeQuery("insert into branches (code, name) values (:code, 'Test Branch')")
                .setParameter("code", code).executeUpdate();
        long profileId = ((Number) entityManager.createNativeQuery("""
                insert into students (user_id, roll_no, full_name, branch_id, batch_year, cgpa, backlogs)
                select :account, :roll, 'Test Student', id, 2027, 8.75, 1 from branches where code = :code
                returning id
                """).setParameter("account", target.getId()).setParameter("roll", roll)
                .setParameter("code", code).getSingleResult()).longValue();

        mvc.perform(get(URL + "/{id}", profileId).with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.is(profileId), Long.class))
                .andExpect(jsonPath("$.rollNo").value(roll))
                .andExpect(jsonPath("$.fullName").value("Test Student"))
                .andExpect(jsonPath("$.branchCode").value(code))
                .andExpect(jsonPath("$.branchName").value("Test Branch"))
                .andExpect(jsonPath("$.batchYear").value(2027))
                .andExpect(jsonPath("$.cgpa").value(8.75))
                .andExpect(jsonPath("$.backlogs").value(1))
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.userId").value(org.hamcrest.Matchers.is(target.getId()), Long.class))
                .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath());

        mvc.perform(get(URL + "/me").with(user(email).roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rollNo").value(roll))
                .andExpect(jsonPath("$.active").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.passwordConfigured").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.email").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.user").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath());
    }

    @Test
    void missingStudentReturnsProfileError() throws Exception {
        mvc.perform(get(URL + "/0").with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Student profile not found"));
    }

    @Test
    void anonymousCallerCannotReadStudentById() throws Exception {
        mvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void nonAdminsCannotReadStudentById(Role role) throws Exception {
        mvc.perform(get(URL + "/1").with(user("caller").roles(role.name())))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-1"})
    void nonNumericPathsDoNotMatchProfileLookup(String path) throws Exception {
        mvc.perform(get(URL + "/{id}", path).with(user("admin").roles("TPO_ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(profile(1, "8")))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void deniesNonAdmins(Role role) throws Exception {
        mvc.perform(post(URL).with(user("caller").roles(role.name()))
                        .contentType(MediaType.APPLICATION_JSON).content(profile(1, "8")))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "10.01", "8.567"})
    void rejectsInvalidCgpa(String cgpa) throws Exception {
        mvc.perform(adminPost(profile(1, cgpa)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.cgpa").exists());
    }

    @Test
    void reportsInvalidFieldsTogether() throws Exception {
        mvc.perform(adminPost("""
                {"rollNo":" ","fullName":"","branchCode":" ","batchYear":1999,"backlogs":-1}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.userId").exists())
                .andExpect(jsonPath("$.errors.rollNo").exists())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.branchCode").exists())
                .andExpect(jsonPath("$.errors.batchYear").exists())
                .andExpect(jsonPath("$.errors.cgpa").exists())
                .andExpect(jsonPath("$.errors.backlogs").exists());
    }

    @Test
    void rejectsNonStudentTarget() throws Exception {
        User target = users.save(User.createInvitedUser(email, Role.TPO_ADMIN));
        mvc.perform(adminPost(profile(target.getId(), "8")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Selected user must have the STUDENT role"));
    }

    @Test
    void rejectsUnknownBranch() throws Exception {
        User target = users.save(User.createInvitedUser(email, Role.STUDENT));
        mvc.perform(adminPost(profile(target.getId(), "8")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Branch not found"));
    }

    @Test
    void adminCreatesProfileAndStudentReadsItBack() throws Exception {
        User target = users.save(User.createInvitedUser(email, Role.STUDENT));
        entityManager.createNativeQuery("insert into branches (code, name) values (:code, 'Test Branch')")
                .setParameter("code", code).executeUpdate();

        mvc.perform(adminPost(profile(target.getId(), "10.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.email").isString())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.passwordConfigured").value(false))
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.branchName").value("Test Branch"));

        entityManager.flush();
        entityManager.clear();
        var saved = students.findByUser_Id(target.getId()).orElseThrow();
        assertNull(saved.getVerifiedBy());
        assertNull(saved.getVerifiedAt());

        mvc.perform(get(URL + "/me").with(user(email).roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId().intValue()))
                .andExpect(jsonPath("$.rollNo").value(roll))
                .andExpect(jsonPath("$.branchCode").value(code))
                .andExpect(jsonPath("$.verified").value(false));

        mvc.perform(adminPost(profile(target.getId(), "10.00")))
                .andExpect(status().isConflict());

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertFalse(students.existsByRollNo(roll));
        assertFalse(users.existsByEmailIgnoreCase(email));
    }
}
