package com.pdms.student.controller;

import com.pdms.auth.service.JwtService;
import com.pdms.student.repository.StudentImportLookup;
import com.pdms.student.service.StudentImportRowService;
import com.pdms.user.entity.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.student-import.max-rows=4", "spring.servlet.multipart.max-file-size=1KB"
})
class StudentImportControllerTest {
    private static final String HEADER = "email,rollNo,fullName,branchCode,batchYear,cgpa,backlogs\n";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private final String key = UUID.randomUUID().toString();
    private final String code = "T" + key.substring(0, 8).toUpperCase(Locale.ROOT);
    private final String suffix = key + "@example.invalid";
    private final String caller = key + "-actor@example.invalid";
    private Long branchId;

    @LocalServerPort private int port;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate db;
    @Autowired private TransactionTemplate transactions;
    @MockitoSpyBean private StudentImportLookup lookup;
    @MockitoSpyBean private StudentImportRowService rowService;

    @BeforeEach
    void createBranch() {
        branchId = db.queryForObject("INSERT INTO branches (code, name) VALUES (?, 'CSV Test') RETURNING id",
                Long.class, code);
    }

    @AfterEach
    void removeCommittedFixtures() {
        // HTTP requests commit on a separate thread, outside any test transaction.
        transactions.executeWithoutResult(status -> {
            db.update("""
                    DELETE FROM students WHERE branch_id = ?
                    AND user_id IN (SELECT id FROM users WHERE email LIKE ?)
                    """, branchId, "%" + suffix);
            db.update("DELETE FROM users WHERE email LIKE ?", "%" + suffix);
            db.update("DELETE FROM users WHERE email=?",caller);
            db.update("DELETE FROM branches WHERE id = ?", branchId);
        });
    }

    @Test
    void inactiveBranchFailsOnlyItsRowWithoutCreatingAccount() throws Exception {
        db.update("UPDATE branches SET active=false WHERE id=?", branchId);
        var errors = importRows(row("inactive", "X"), 0, 1);
        assertTrue(errors.toString().contains("inactive"));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM users WHERE email=?", Integer.class, "inactive" + suffix));
    }

    private String row(String name, String roll) {
        return name + suffix + "," + roll + key + ",\"Sharma, Rahul\"," + code + ",2027,8.50,0\n";
    }

    private HttpResponse<String> upload(Role role, String csv) throws Exception {
        String boundary = "test-" + key;
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"students.csv\"\r\n"
                + "Content-Type: text/csv\r\n\r\n" + csv + "\r\n--" + boundary + "--\r\n";
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/students/import"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (role != null) {
            db.update("INSERT INTO users(email,role) VALUES (?,?) ON CONFLICT DO NOTHING",caller,role.name());
            var identity = new TestingAuthenticationToken(caller, null, "ROLE_" + role.name());
            request.header("Authorization", "Bearer " + jwt.generateToken(identity));
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode importRows(String rows, int successful, int failed) throws Exception {
        var response = upload(Role.TPO_ADMIN, HEADER + rows);
        assertEquals(200, response.statusCode(), response::body);
        var summary = mapper.readTree(response.body());
        assertEquals(successful + failed, summary.get("totalRows").asInt());
        assertEquals(successful, summary.get("successfulRows").asInt());
        assertEquals(failed, summary.get("failedRows").asInt());
        return summary.get("errors");
    }

    private void assertCounts(int expected) {
        assertEquals(expected, db.queryForObject("SELECT count(*) FROM users WHERE email LIKE ?",
                Integer.class, "%" + suffix));
        assertEquals(expected, db.queryForObject("SELECT count(*) FROM students WHERE branch_id = ?",
                Integer.class, branchId));
    }

    @Test
    void importsValidRowsAroundInvalidDataAndReturnsOrderedErrors() throws Exception {
        var errors = importRows(row("a", "A") + row("b", "B").replace("8.50,0", "abc,-1")
                + row("c", "C").replace("," + code + ",", ",X" + code + ",") + row("d", "D"), 2, 2);
        assertEquals(3, errors.size());
        assertEquals(3, errors.get(0).get("rowNumber").asInt());
        assertEquals("cgpa", errors.get(0).get("field").asString());
        assertEquals("backlogs", errors.get(1).get("field").asString());
        assertEquals(4, errors.get(2).get("rowNumber").asInt());
        assertEquals("branchCode", errors.get(2).get("field").asString());
        assertCounts(2);
        assertEquals(2, db.queryForObject("""
                SELECT count(*) FROM students s JOIN users u ON s.user_id = u.id
                WHERE u.email IN (?, ?) AND u.role = 'STUDENT' AND u.password_hash IS NULL
                  AND s.branch_id = ? AND NOT s.is_verified AND s.full_name = 'Sharma, Rahul'
                  AND s.cgpa = 8.50 AND s.batch_year = 2027 AND s.backlogs = 0
                """, Integer.class, "a" + suffix, "d" + suffix, branchId));
    }

    @Test
    void repeatedFileReportsBothConflictsWithoutCreatingAnotherAccount() throws Exception {
        String data = row("a", "A");
        assertTrue(importRows(data, 1, 0).isEmpty());
        var errors = importRows(data, 0, 1);
        assertEquals(2, errors.size());
        assertEquals("email", errors.get(0).get("field").asString());
        assertEquals("rollNo", errors.get(1).get("field").asString());
        assertCounts(1);
    }

    @Test
    void lateRollConflictRollsBackAccountAndAllowsNextRowToCommit() throws Exception {
        importRows(row("first", "A"), 1, 0);
        // Simulate a stale precheck. The actual inserts and unique constraint are real.
        doReturn(Set.of()).when(lookup).existingRollNumbers(Set.of("A" + key, "B" + key));
        var errors = importRows(row("conflict", "A") + row("last", "B"), 1, 1);
        verify(rowService).importRow(argThat(row -> row.email().equals("conflict" + suffix)));
        assertEquals(1, errors.size());
        assertEquals(2, errors.get(0).get("rowNumber").asInt());
        assertEquals("rollNo", errors.get(0).get("field").asString());
        assertCounts(2);
        assertEquals(0, db.queryForObject("SELECT count(*) FROM users WHERE email = ?",
                Integer.class, "conflict" + suffix));
        assertEquals(2, db.queryForObject("""
                SELECT count(*) FROM students s JOIN users u ON s.user_id = u.id WHERE u.email IN (?, ?)
                """, Integer.class, "first" + suffix, "last" + suffix));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", HEADER, "email,rollNo\na@example.invalid,001\n"})
    void rejectsInvalidFileBeforeWriting(String csv) throws Exception {
        assertEquals(400, upload(Role.TPO_ADMIN, csv).statusCode());
        assertCounts(0);
    }

    @Test
    void rejectsEntireFileWhenLastRowExceedsLimit() throws Exception {
        String csv = HEADER + row("a", "A") + row("b", "B") + row("c", "C") + row("d", "D") + row("e", "E");
        assertEquals(400, upload(Role.TPO_ADMIN, csv).statusCode());
        assertCounts(0);
    }

    @Test
    void servletRejectsOversizedFile() throws Exception {
        var response = upload(Role.TPO_ADMIN, HEADER + "x".repeat(1025));
        assertEquals(413, response.statusCode());
        var problem = mapper.readTree(response.body());
        assertEquals(413,problem.get("status").asInt());
        assertEquals(response.headers().firstValue("X-Request-ID").orElseThrow(),problem.get("requestId").asString());
        assertCounts(0);
    }

    @Test
    void missingTokenReturnsUnauthorized() throws Exception {
        assertEquals(401, upload(null, HEADER + row("a", "A")).statusCode());
        assertCounts(0);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "TPO_ADMIN", mode = EnumSource.Mode.EXCLUDE)
    void nonAdminsCannotImport(Role role) throws Exception {
        assertEquals(403, upload(role, HEADER + row("a", "A")).statusCode());
        assertCounts(0);
    }
}
