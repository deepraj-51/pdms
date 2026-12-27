package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.user.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.MediaType.APPLICATION_JSON;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class RoundControllerTest extends ApplicationFixture {
    private static final String ROOT = "/api/v1/rounds/";
    private static final String OWN = "/api/v1/students/me/rounds/";
    private String list;
    private long app;
    private String recruiter;

    @BeforeEach
    void prepare() {
        list = "/api/v1/drives/" + drive + "/rounds";
        app = db.queryForObject("INSERT INTO applications(student_id,drive_id) VALUES (?,?) RETURNING id",
                Long.class, student, drive);
        db.update("UPDATE drives SET status='CLOSED' WHERE id=?", drive);
        var user = user(Role.COMPANY_RECRUITER);
        recruiter = token(user);
        long profile = db.queryForObject("INSERT INTO recruiter_profiles(user_id,company_id) VALUES (?,?) RETURNING id",
                Long.class, user.getId(), company);
        db.update("INSERT INTO drive_recruiters(drive_id,recruiter_id,company_id) VALUES (?,?,?)", drive, profile, company);
    }

    private String config(int n) {
        return """
                {"name":"Round %d","seqNo":%d,"scheduledAt":"2030-01-01T10:00:00Z","venue":"Hall"}
                """.formatted(n,n);
    }

    private long create(int n) throws Exception {
        mvc.perform(post(list).header(AUTH,adminToken).contentType(APPLICATION_JSON).content(config(n)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SCHEDULED"));
        entities.clear();
        return db.queryForObject("SELECT id FROM rounds WHERE drive_id=? AND seq_no=?", Long.class, drive,n);
    }

    private ResultActions command(long round, String action) throws Exception {
        var response = mvc.perform(put(ROOT+round+"/"+action).header(AUTH,adminToken));
        entities.flush();
        entities.clear();
        return response;
    }

    private ResultActions record(long round, String result) throws Exception {
        var response = mvc.perform(put(ROOT+round+"/results/"+app).header(AUTH,recruiter)
                .contentType(APPLICATION_JSON).content("{\"result\":\""+result+"\"}"));
        entities.flush();
        entities.clear();
        return response;
    }

    private ResultActions upload(long round,String rows) throws Exception {
        return mvc.perform(multipart(ROOT+round+"/results/import")
                .file("file", ("applicationId,result\r\n"+rows).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .header(AUTH,recruiter));
    }

    private String applicationStatus() {
        return db.queryForObject("SELECT status FROM applications WHERE id=?",String.class,app);
    }

    private long anotherCandidate(String status) {
        var account = user(Role.STUDENT);
        long profile = db.queryForObject("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs)
                VALUES (?,?,'Candidate',?,2028,8,0) RETURNING id
                """,Long.class,account.getId(),"R"+account.getId(),branch);
        return db.queryForObject("""
                INSERT INTO applications(student_id,drive_id,status,withdrawn_at)
                VALUES (?,?,?,CASE WHEN ? THEN now() END) RETURNING id
                """,Long.class,profile,drive,status,status.equals("WITHDRAWN"));
    }

    @Test
    void historyUsesAccountOwnershipEvenWhenProfileAndAccountIdsDiffer() throws Exception {
        var owner = user(Role.STUDENT);
        if (owner.getId() == student) owner = user(Role.STUDENT);
        db.update("UPDATE students SET user_id=? WHERE id=?", owner.getId(), student);
        long round = create(1);
        command(round,"start").andExpect(status().isOk());
        record(round,"PASSED").andExpect(status().isOk());
        command(round,"publish").andExpect(status().isOk());
        String history = MINE+"/"+app+"/rounds";
        mvc.perform(get(history).header(AUTH,token(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].result").value("PASSED"));
        mvc.perform(get(history).header(AUTH,studentToken)).andExpect(status().isNotFound());
    }

    @Test
    void mixedBatchOnlyAdvancesPassedParticipantsAndPreservesOriginalRoster() throws Exception {
        long absent = anotherCandidate("APPLIED");
        long withdrawn = anotherCandidate("WITHDRAWN");
        long first = create(1);
        long second = create(2);
        command(first,"start").andExpect(status().isOk());
        upload(first,app+",PASSED\n"+withdrawn+",FAILED").andExpect(status().isBadRequest());
        mvc.perform(get(ROOT+first+"/stats").header(AUTH,adminToken)).andExpect(jsonPath("$.pending").value(2));
        upload(first,app+",PASSED\n"+absent+",ABSENT").andExpect(jsonPath("$.changed").value(2));
        command(first,"publish").andExpect(status().isOk());
        command(second,"start").andExpect(status().isOk());
        mvc.perform(get(ROOT+second+"/candidates").header(AUTH,recruiter))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].applicationId").value(app));
        mvc.perform(get(ROOT+first+"/stats").header(AUTH,adminToken)).andExpect(jsonPath("$.totalCandidates").value(2))
                .andExpect(jsonPath("$.absent").value(1));
        assertEquals("WITHDRAWN",db.queryForObject("SELECT status FROM applications WHERE id=?",String.class,withdrawn));
        assertEquals("REJECTED",db.queryForObject("SELECT status FROM applications WHERE id=?",String.class,absent));
        assertEquals(5,db.queryForObject("SELECT count(*) FROM notifications WHERE drive_id=?",Integer.class,drive));
    }

    @Test
    void openDriveCannotStartAndDuplicateSequenceConflicts() throws Exception {
        db.update("UPDATE drives SET status='OPEN' WHERE id=?",drive);
        long id = create(1);
        command(id,"start").andExpect(status().isConflict());
        mvc.perform(post(list).header(AUTH,adminToken).contentType(APPLICATION_JSON).content(config(1)))
                .andExpect(status().isConflict());
    }

    @Test
    void draftCorrectionPublicationAndSelection() throws Exception {
        long one = create(1);
        long two = create(2);
        command(one,"start").andExpect(status().isOk());
        mvc.perform(get(ROOT+one+"/candidates").header(AUTH,recruiter)).andExpect(jsonPath("$[0].applicationId").value(app));
        record(one,"FAILED").andExpect(status().isOk());
        mvc.perform(get(OWN+one+"/result").header(AUTH,studentToken)).andExpect(status().isNotFound());
        mvc.perform(get(MINE+"/"+app+"/rounds").header(AUTH,studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].round.id").value(one))
                .andExpect(jsonPath("$[0].result").doesNotExist());
        assertEquals("APPLIED",applicationStatus());
        record(one,"PASSED").andExpect(status().isOk());
        command(one,"publish").andExpect(status().isOk());
        assertEquals("SHORTLISTED",applicationStatus());
        mvc.perform(get(OWN+one+"/result").header(AUTH,studentToken)).andExpect(jsonPath("$.result").value("PASSED"));
        command(two,"start").andExpect(status().isOk());
        mvc.perform(get(ROOT+two+"/results/template").header(AUTH,recruiter))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(app+",")));
        upload(two,app+",PASSED").andExpect(jsonPath("$.changed").value(1));
        mvc.perform(get(ROOT+two+"/results/export").header(AUTH,adminToken))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(app+",PASSED")));
        command(two,"publish").andExpect(status().isOk());
        assertEquals("SELECTED",applicationStatus());
        assertEquals(java.util.List.of("ROUND_STARTED","ROUND_PASSED","ROUND_STARTED","ROUND_SELECTED"),
                db.queryForList("SELECT notification_type FROM notifications WHERE drive_id=? ORDER BY id",String.class,drive));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type='APPLICATION' AND entity_id=?",
                Integer.class,app));
        record(two,"ABSENT").andExpect(status().isConflict());
        command(two,"publish").andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings={"ABSENT","FAILED"})
    void eliminatedCannotProgress(String result) throws Exception {
        long one = create(1);
        long two = create(2);
        command(one,"start").andExpect(status().isOk());
        record(one,result).andExpect(status().isOk());
        command(one,"publish").andExpect(status().isOk());
        assertEquals("REJECTED",applicationStatus());
        command(two,"start").andExpect(status().isOk());
        mvc.perform(get(ROOT+two+"/candidates").header(AUTH,adminToken)).andExpect(jsonPath("$").isEmpty());
        record(two,"PASSED").andExpect(status().isBadRequest());
    }

    @Test
    void rejectsIncompleteOrOutOfOrderPublicationAndPlanChanges() throws Exception {
        long first = create(1);
        long next = create(2);
        command(next,"start").andExpect(status().isConflict());
        command(first,"start").andExpect(status().isOk());
        command(first,"publish").andExpect(status().isConflict());
        mvc.perform(delete(ROOT+next).header(AUTH,adminToken)).andExpect(status().isConflict());
        mvc.perform(get(ROOT+first+"/stats").header(AUTH,recruiter)).andExpect(jsonPath("$.pending").value(1))
                .andExpect(jsonPath("$.readyForPublication").value(false));
        mvc.perform(put("/api/v1/drives/"+drive+"/status").header(AUTH,adminToken)
                .contentType(APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}")).andExpect(status().isConflict());
    }

    @Test
    void invalidBatchLeavesPreviousResultsUntouched() throws Exception {
        long id = create(1);
        command(id,"start");
        record(id,"FAILED");
        upload(id,app+",PASSED\n"+app+",ABSENT\n0,INVALID").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(3));
        mvc.perform(get(ROOT+id+"/results").header(AUTH,adminToken)).andExpect(jsonPath("$[0].result").value("FAILED"));
    }

    @Test
    void assignmentAndOwnershipRequired() throws Exception {
        long id = create(1);
        command(id,"start");
        mvc.perform(get(list)).andExpect(status().isUnauthorized());
        mvc.perform(get(list).header(AUTH,studentToken)).andExpect(status().isForbidden());
        mvc.perform(put(ROOT+id+"/publish").header(AUTH,recruiter)).andExpect(status().isForbidden());
        mvc.perform(get(ROOT+id+"/results").header(AUTH,token(user(Role.COMPANY_RECRUITER))))
                .andExpect(status().isForbidden());
        mvc.perform(get(MINE+"/"+app+"/rounds").header(AUTH,token(user(Role.STUDENT))))
                .andExpect(status().isNotFound());
        db.update("DELETE FROM drive_recruiters WHERE drive_id=?",drive);
        record(id,"PASSED").andExpect(status().isForbidden());
    }

    @Test
    void editAndDeleteScheduledRound() throws Exception {
        long id = create(1);
        mvc.perform(put(ROOT+id).header(AUTH,adminToken).contentType(APPLICATION_JSON).content(config(3)))
                .andExpect(jsonPath("$.seqNo").value(3));
        mvc.perform(get(ROOT+id).header(AUTH,recruiter)).andExpect(jsonPath("$.seqNo").value(3));
        mvc.perform(delete(ROOT+id).header(AUTH,adminToken)).andExpect(status().isNoContent());
        entities.flush();
        mvc.perform(get(list).header(AUTH,adminToken)).andExpect(jsonPath("$").isEmpty());
    }
}
