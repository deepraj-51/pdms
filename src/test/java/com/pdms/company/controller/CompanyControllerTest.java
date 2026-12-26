package com.pdms.company.controller;

import com.pdms.user.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class CompanyControllerTest {
    private static final String URL = "/api/v1/companies";
    private final String name = "Example " + UUID.randomUUID();
    private final String actor = UUID.randomUUID() + "@example.invalid";
    private final RequestPostProcessor admin = user(actor).roles("TPO_ADMIN");
    @Autowired private JdbcTemplate db;
    @Autowired private ObjectMapper mapper;
    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        db.update("INSERT INTO users(email,role) VALUES (?, 'TPO_ADMIN')", actor);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String name, String website) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("name", name, "website", website)));
    }

    private long insert(String value) {
        return db.queryForObject("INSERT INTO companies(name) VALUES (?) RETURNING id", Long.class, value);
    }

    @Test
    void createReadAndReplaceCompany() throws Exception {
        String website = "https://example.org/about";
        var response = mvc.perform(body(post(URL), " " + name + " ", " " + website + " ").with(admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.website").value(website))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists())
                .andReturn().getResponse();
        long id = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        mvc.perform(get(URL + "/" + id).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.website").value(website));
        mvc.perform(put(URL + "/" + id).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("name", name + " Ltd"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(name + " Ltd"))
                .andExpect(jsonPath("$.website").doesNotExist());
        assertEquals(java.util.List.of("COMPANY_CREATED", "COMPANY_UPDATED"), db.queryForList("""
                SELECT action FROM audit_logs a JOIN users u ON u.id=a.user_id
                WHERE a.entity_type='COMPANY' AND a.entity_id=? AND u.email=? ORDER BY a.id
                """, String.class, id, actor));
        assertTrue(db.queryForObject("SELECT name = ? AND website IS NULL FROM companies WHERE id = ?",
                Boolean.class, name + " Ltd", id));
    }

    @Test
    void allowsCaseChangeOnSameRecordAndReturnsTriggerTimestamp() throws Exception {
        long id = db.queryForObject("""
                INSERT INTO companies(name, updated_at) VALUES (?, CURRENT_TIMESTAMP - INTERVAL '1 day')
                RETURNING id
                """, Long.class, name);
        var result = mvc.perform(body(put(URL + "/" + id), name.toUpperCase(Locale.ROOT), "http://example.org")
                        .with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(name.toUpperCase(Locale.ROOT))).andReturn();
        String time = mapper.readTree(result.getResponse().getContentAsByteArray()).get("updatedAt").asString();
        assertTrue(db.queryForObject("SELECT updated_at = CAST(? AS timestamptz) FROM companies WHERE id = ?",
                Boolean.class, time, id));
    }

    @Test
    void conflictingCreateAndRenameLeaveRecordsIntact() throws Exception {
        insert(name);
        long id = insert(name + " Other");
        String duplicate = " " + name.toUpperCase(Locale.ROOT) + " ";
        mvc.perform(body(post(URL), duplicate, "").with(admin)).andExpect(status().isConflict());
        mvc.perform(body(put(URL + "/" + id), duplicate, "").with(admin)).andExpect(status().isConflict());
        assertEquals(name + " Other", db.queryForObject("SELECT name FROM companies WHERE id = ?", String.class, id));
    }

    @Test
    void databaseEnforcesNormalizedUniquenessIndependently() {
        insert(name);
        assertThrows(DuplicateKeyException.class, () -> insert(" " + name.toUpperCase(Locale.ROOT) + " "));
    }

    @Test
    void searchesByPartialNameAndPaginatesInDescendingOrder() throws Exception {
        insert(name + " A");
        insert(name + " B");
        insert(name + " C");
        mvc.perform(get(URL).with(admin).param("search", " " + name.substring(2).toUpperCase(Locale.ROOT) + " ")
                        .param("size", "2").param("sortBy", "name").param("direction", "DESC"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].name").value(name + " C"))
                .andExpect(jsonPath("$.content[1].name").value(name + " B"))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));
        mvc.perform(get(URL).with(admin).param("search", name).param("page", "1").param("size", "2")
                        .param("sortBy", "name").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].name").value(name + " A"))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void defaultsAndLiteralWildcardSearch() throws Exception {
        insert(name + "X");
        mvc.perform(get(URL).with(admin).param("search", name + "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(URL).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void validatesPaginationAndSort() throws Exception {
        mvc.perform(get(URL).with(admin).param("page", "-1").param("size", "101")
                        .param("sortBy", "unknown").param("direction", "sideways"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.page").exists())
                .andExpect(jsonPath("$.errors.size").exists()).andExpect(jsonPath("$.errors.sortBy").exists())
                .andExpect(jsonPath("$.errors.direction").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://example.org", "invalid", "https:///path", "http://a b", "http://example.org:99999"})
    void rejectsInvalidWebsites(String website) throws Exception {
        mvc.perform(body(post(URL), name, website).with(admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.website").exists());
    }

    @Test
    void enforcesRequiredNameAndLengthLimits() throws Exception {
        mvc.perform(body(post(URL), " ", "").with(admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
        mvc.perform(body(put(URL + "/0"), "a".repeat(181), "https://example.org/" + "x".repeat(500)).with(admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.website").exists());
    }

    @Test
    void missingCompanyReturns404() throws Exception {
        mvc.perform(get(URL + "/0").with(admin)).andExpect(status().isNotFound());
        mvc.perform(body(put(URL + "/0"), name, "").with(admin)).andExpect(status().isNotFound());
    }

    @Test
    void anonymousRequestsRequireLogin() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(body(post(URL), name, "")).andExpect(status().isUnauthorized());
        mvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
        mvc.perform(body(put(URL + "/1"), name, "")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void onlyAdminsCanManageCompanies(Role role) throws Exception {
        var caller = user("caller").roles(role.name());
        mvc.perform(get(URL).with(caller)).andExpect(status().isForbidden());
        mvc.perform(body(post(URL), name, "").with(caller)).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/1").with(caller)).andExpect(status().isForbidden());
        mvc.perform(body(put(URL + "/1"), name, "").with(caller)).andExpect(status().isForbidden());
    }
}
