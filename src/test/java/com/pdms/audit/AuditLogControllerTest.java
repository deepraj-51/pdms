package com.pdms.audit;

import com.pdms.user.entity.Role;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class AuditLogControllerTest {
    static final String URL = "/api/v1/audit-logs";
    static final String START = "2026-02-10T18:30:00Z";
    final String email = UUID.randomUUID() + "@example.invalid";
    final long target = java.util.concurrent.ThreadLocalRandom.current().nextLong(1000000, 2000000000);
    final String history = URL + "?entityType=student&entityId=" + target;
    final org.springframework.test.web.servlet.request.RequestPostProcessor admin = user(email).roles("TPO_ADMIN");
    @Autowired JdbcTemplate db;
    MockMvc mvc;
    Long actor;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        actor = db.queryForObject("INSERT INTO users(email,role) VALUES (?, 'TPO_ADMIN') RETURNING id",
                Long.class, email);
    }

    long insert(Long user, String type, String action, String date, String details) {
        return db.queryForObject("""
                INSERT INTO audit_logs(user_id,entity_type,entity_id,action,created_at,details,reason)
                VALUES (?,?,?,?,CAST(? AS timestamptz),CAST(? AS jsonb),'private-note') RETURNING id
                """, Long.class, user, type, target, action, date, details);
    }

    @Test
    void combinedFiltersRespectLocalMidnightAndLiteralSearch() throws Exception {
        for (String date : new String[]{"2026-02-10T18:29:59Z",START,"2026-02-11T18:29:59.999999Z","2026-02-11T18:30:00Z"}) {
            insert(actor,"STUDENT","STUDENT_VERIFIED",date,"{}");
        }
        insert(actor,"STUDENT","STUDENT_ACADEMICS_UPDATED",START,"{}");
        insert(actor,"BRANCH","BRANCH_UPDATED",START,"{}");
        mvc.perform(get(history).with(admin).param("actorId",actor.toString()).param("actorType","user")
                        .param("search",email.toUpperCase()).param("action","student_verified")
                        .param("fromDate","2026-02-11").param("toDate","2026-02-11"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].actorEmail").value(email))
                .andExpect(jsonPath("$.content[0].details").doesNotHaveJsonPath());
        mvc.perform(get(history).with(admin).param("search","%")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(history).with(admin).param("search","verified")).andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void equalTimestampsUseStableIdOrder() throws Exception {
        long first = insert(actor,"STUDENT","STUDENT_VERIFIED",START,"{}");
        long second = insert(actor,"STUDENT","STUDENT_VERIFIED",START,"{}");
        mvc.perform(get(history+"&size=1").with(admin)).andExpect(jsonPath("$.content[0].id").value(is(second),Long.class))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get(history+"&size=1&page=1").with(admin))
                .andExpect(jsonPath("$.content[0].id").value(is(first),Long.class));
        mvc.perform(get(history+"&size=1&direction=asc").with(admin))
                .andExpect(jsonPath("$.content[0].id").value(is(first),Long.class));
    }

    @ParameterizedTest
    @CsvSource({"USER,PASSWORD_RESET_REQUESTED,ANONYMOUS","OFFER,OFFER_EXPIRED,SYSTEM","OTHER,LEGACY,UNKNOWN"})
    void preservesNullActors(String type, String action, String kind) throws Exception {
        long id = insert(null,type,action,START,"{\"token\":\"private-value\"}");
        mvc.perform(get(URL).with(admin).param("actorType",kind).param("entityType",type)
                        .param("entityId",Long.toString(target)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].actorType").value(kind));
        mvc.perform(get(URL+"/"+id).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.actorType").value(kind)).andExpect(content().string(not(containsString("private"))));
    }

    @Test
    void allowlistExcludesSensitiveAndUnexpectedNestedValues() throws Exception {
        long id = insert(actor,"STUDENT","STUDENT_ACADEMICS_UPDATED",START,"""
                {"previous":{"cgpa":7.5,"passwordHash":"private-hash"},
                 "updated":{"cgpa":9,"verified":false,"branchCode":{"token":"private-token"}},
                 "jwt":"private-jwt","email":"private-email"}
                """);
        mvc.perform(get(URL+"/"+id).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.details.previous.cgpa").value(7.5))
                .andExpect(jsonPath("$.details.updated.cgpa").value(9))
                .andExpect(jsonPath("$.details.updated.verified").value(false))
                .andExpect(content().string(not(containsString("private"))));
        long round = insert(actor,"ROUND","ROUND_RESULTS_EDITED",START,"""
                {"changes":[{"applicationId":12,"updated":"PASS","password":"private"}],"instructions":"private"}
                """);
        mvc.perform(get(URL+"/"+round).with(admin)).andExpect(jsonPath("$.details.changes[0].applicationId").value(12))
                .andExpect(content().string(not(containsString("private"))));
    }

    @Test
    void optionsComeFromRecordedEventsAndReadsAreSideEffectFree() throws Exception {
        insert(actor,"BRANCH","BRANCH_UPDATED",START,"{}");
        var before = db.queryForObject("SELECT count(*) FROM audit_logs",Long.class);
        mvc.perform(get(URL+"/options").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.actions",hasItem("BRANCH_UPDATED")))
                .andExpect(jsonPath("$.entityTypes",hasItem("BRANCH")));
        mvc.perform(get(URL+"/0").with(admin)).andExpect(status().isNotFound());
        assertEquals(before,db.queryForObject("SELECT count(*) FROM audit_logs",Long.class));
    }

    @ParameterizedTest
    @ValueSource(strings={"page=-1","size=0","size=101","actorId=0","entityId=1","actorType=OTHER",
            "direction=sideways","fromDate=2026-03-01&toDate=2026-02-01","fromDate=invalid"})
    void invalidQuery(String query) throws Exception {
        mvc.perform(get(URL+"?"+query).with(admin)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @EnumSource(value=Role.class, names="TPO_ADMIN", mode=EnumSource.Mode.EXCLUDE)
    void restrictedForEveryOtherRole(Role role) throws Exception {
        for (String path : new String[]{URL,URL+"/1",URL+"/options"}) {
            mvc.perform(get(path).with(user("other").roles(role.name()))).andExpect(status().isForbidden());
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void noOpDoesNotAddCompanyEventAndFullUrlsStayPrivate() throws Exception {
        long id = db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id",Long.class,email);
        String json = "{\"name\":\""+email+"\",\"website\":\"https://example.org/private?token=private\"}";
        for (int i=0; i<2; i++) {
            mvc.perform(put("/api/v1/companies/"+id).with(admin).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isOk());
        }
        String details = db.queryForObject("SELECT details::text FROM audit_logs WHERE entity_type='COMPANY' AND entity_id=?",
                String.class,id);
        assertFalse(details.contains("private"));
        assertTrue(details.contains("example.org"));
    }

    @Test
    void failedAuditActorLookupRollsBackCompany() throws Exception {
        TestTransaction.end(); // remove the actor, then let the HTTP request own its transaction
        mvc.perform(post("/api/v1/companies").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\""+email+"\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("User not found"));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM companies WHERE name=?",Integer.class,email));
    }
}
