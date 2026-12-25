package com.pdms.branch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class BranchControllerTest {
    private static final String URL = "/api/v1/branches";
    private final String code = "B" + UUID.randomUUID().toString().substring(0, 9).toUpperCase();
    private final String email = code + "@example.invalid";
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    private MockMvc mvc;
    private long actor;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        actor = db.queryForObject("INSERT INTO users(email,role) VALUES (?, 'TPO_ADMIN') RETURNING id",
                Long.class, email);
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request) {
        return request.with(user(email).roles("TPO_ADMIN")).contentType(MediaType.APPLICATION_JSON);
    }

    private long create() throws Exception {
        var response = mvc.perform(admin(post(URL)).content("""
                {"code":" %s ","name":" Computing "}
                """.formatted(code.toLowerCase())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value("Computing")).andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").exists()).andExpect(jsonPath("$.updatedAt").exists())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    @Test
    void lifecycleRecordsOnlyRealChanges() throws Exception {
        long id = create();
        String path = URL + "/" + id;
        for (int i = 0; i < 2; i++) {
            mvc.perform(admin(put(path)).content("{\"name\":\"Science\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(code));
            mvc.perform(admin(put(path + "/status")).content("{\"active\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        }
        mvc.perform(admin(get(path))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Science"));
        mvc.perform(get(URL + "/options").with(user("student").roles("STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.code == '" + code + "')]").isEmpty());
        mvc.perform(admin(put(path + "/status")).content("{\"active\":true}")).andExpect(status().isOk());
        mvc.perform(get(URL + "/options").with(user("recruiter").roles("COMPANY_RECRUITER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.code == '" + code + "')]").isNotEmpty());
        assertEquals(List.of("BRANCH_CREATED","BRANCH_UPDATED","BRANCH_DEACTIVATED","BRANCH_ACTIVATED"),
                db.queryForList("""
                    SELECT action FROM audit_logs WHERE entity_type='BRANCH' AND entity_id=? AND user_id=? ORDER BY id
                    """, String.class, id, actor));
        assertTrue(db.queryForObject("""
                SELECT details->'previous'->>'name'='Computing' AND details->'updated'->>'name'='Science'
                FROM audit_logs WHERE entity_id=? AND action='BRANCH_UPDATED'
                """, Boolean.class, id));
    }

    @Test
    void searchesByNameOrCodeWithStatusAndStablePagination() throws Exception {
        db.update("INSERT INTO branches(code,name,active) VALUES (?,?,true),(?,?,true),(?,?,false)",
                code+"A",code+" Computing",code+"B",code+" Maths",code+"C",code+" Arts");
        mvc.perform(admin(get(URL)).param("search",code.toLowerCase()).param("active","true")
                        .param("page","1").param("size","1").param("sortBy","name").param("direction","desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].code").value(code+"A"));
        mvc.perform(admin(get(URL)).param("search",code+" arts").param("active","false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].code").value(code+"C"));
        mvc.perform(admin(get(URL)).param("search",code+"b"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void duplicateAndCodeChangeRejected() throws Exception {
        long id = create();
        mvc.perform(admin(post(URL)).content("{\"code\":\""+code+"\",\"name\":\"Duplicate\"}"))
                .andExpect(status().isConflict());
        mvc.perform(admin(put(URL+"/"+id)).content("{\"code\":\"NEW\",\"name\":\"Change\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void failureResolvingAuditActorRollsBackFlushedInsert() throws Exception {
        TestTransaction.end();
        mvc.perform(admin(post(URL)).content("{\"code\":\""+code+"\",\"name\":\"Rollback\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("User not found"));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM branches WHERE code=?", Integer.class, code));
    }

    @ParameterizedTest
    @ValueSource(strings={"page=-1","size=101","size=0","sortBy=password","direction=other"})
    void invalidListParameters(String query) throws Exception {
        mvc.perform(admin(get(URL+"?"+query))).andExpect(status().isBadRequest());
    }

    @Test
    void invalidBodiesAndUnknownIds() throws Exception {
        mvc.perform(admin(post(URL)).content("{\"code\":\" \",\"name\":\"Test\"}")).andExpect(status().isBadRequest());
        mvc.perform(admin(put(URL+"/0/status")).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(admin(get(URL+"/0"))).andExpect(status().isNotFound());
        mvc.perform(get(URL+"/options")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings={"STUDENT","COMPANY_RECRUITER","TPO_VOLUNTEER"})
    void onlyAdminsManageBranches(String role) throws Exception {
        var caller = user("other").roles(role);
        for (var request : List.of(get(URL),get(URL+"/1"),post(URL).content("{\"name\":\"A\",\"code\":\"ABC\"}"),
                put(URL+"/1").content("{\"name\":\"A\"}"),put(URL+"/1/status").content("{\"active\":false}"))) {
            mvc.perform(request.with(caller).contentType(MediaType.APPLICATION_JSON)).andExpect(status().isForbidden());
        }
    }
}
