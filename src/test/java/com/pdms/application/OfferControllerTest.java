package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.offer.service.OfferService;
import com.pdms.user.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import static org.springframework.http.MediaType.APPLICATION_JSON;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class OfferControllerTest extends ApplicationFixture {
    private static final String ALL = "/api/v1/offers";
    private static final String OWN = "/api/v1/students/me/offers";
    private static final String SUMMARY = "/api/v1/students/me/placement-summary";
    private String issue;
    private String byDrive;
    private long app;
    @Autowired OfferService service;

    @BeforeEach
    void prepare() {
        db.update("UPDATE drives SET status='COMPLETED' WHERE id=?", drive);
        app = db.queryForObject("INSERT INTO applications(student_id,drive_id,status) VALUES (?,?,'SELECTED') RETURNING id",
                Long.class, student, drive);
        issue = APP+app+"/offer";
        byDrive = "/api/v1/drives/"+drive+"/offers";
    }

    private String deadline(int days) {
        return "\"responseDeadline\":\"" + Instant.now().plusSeconds(86400L*days) + "\"";
    }

    private ResultActions create(String terms) throws Exception {
        return mvc.perform(post(issue).header(AUTH,adminToken).contentType(APPLICATION_JSON)
                .content("{"+terms+","+deadline(2)+"}"));
    }

    private long issued() throws Exception {
        create("\"ctcLpa\":8.50").andExpect(status().isCreated())
                .andExpect(jsonPath("$.offerType").value("FULL_TIME"));
        entities.clear();
        return db.queryForObject("SELECT id FROM offers WHERE application_id=?",Long.class,app);
    }

    private ResultActions respond(long id, String action) throws Exception {
        var result = mvc.perform(put(OWN+"/"+id+"/"+action).header(AUTH,studentToken));
        entities.clear();
        return result;
    }

    private int countEvents(long id) {
        return db.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type='OFFER' AND entity_id=?",
                Integer.class,id);
    }

    @Test
    void issueExtendAcceptAndRetryWithoutExtraMessages() throws Exception {
        long id = issued();
        create("\"ctcLpa\":9").andExpect(status().isConflict());
        mvc.perform(put(ALL+"/"+id+"/deadline").header(AUTH,adminToken).contentType(APPLICATION_JSON)
                .content("{"+deadline(1)+"}")).andExpect(status().isConflict());
        mvc.perform(put(ALL+"/"+id+"/deadline").header(AUTH,adminToken).contentType(APPLICATION_JSON)
                .content("{"+deadline(3)+"}")).andExpect(status().isOk());
        respond(id,"accept").andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.respondedAt").isNotEmpty());
        respond(id,"accept").andExpect(status().isOk());
        respond(id,"decline").andExpect(status().isConflict());
        assertEquals(3,countEvents(id));
        assertEquals(4,db.queryForObject("SELECT count(*) FROM notifications WHERE drive_id=?",Integer.class,drive));
        assertEquals(2,db.queryForObject("""
                SELECT count(DISTINCT user_id) FROM notifications WHERE drive_id=? AND notification_type='OFFER_ACCEPTED'
                AND user_id IN (?,?)
                """,Integer.class,drive,admin.getId(),account.getId()));
        assertEquals("SELECTED",db.queryForObject("SELECT status FROM applications WHERE id=?",String.class,app));
        mvc.perform(get(SUMMARY).header(AUTH,studentToken)).andExpect(jsonPath("$.acceptedOffers").value(1))
                .andExpect(jsonPath("$.hasAcceptedFullTimeOffer").value(true))
                .andExpect(jsonPath("$.placementPolicyThresholdLpa").value(16.0));
    }

    @Test
    void declinedPackageStillBlocksEqualThreshold() throws Exception {
        long id = issued();
        mvc.perform(put(OWN+"/"+id+"/decline").header(AUTH,studentToken).contentType(APPLICATION_JSON)
                .content("{\"declineReason\":\"Location\"}")).andExpect(jsonPath("$.declineReason").value("Location"));
        respond(id,"decline").andExpect(jsonPath("$.declineReason").value("Location"));
        respond(id,"accept").andExpect(status().isConflict());
        assertEquals(2,countEvents(id));
        long next = drive("Other","OPEN","16");
        mvc.perform(post("/api/v1/drives/"+next+"/applications").header(AUTH,studentToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.reasons[0].code").value("PLACEMENT_POLICY_FAILED"));
    }

    @Test
    void deadlineEnforcedBeforeWorkerThenExpiredOnce() throws Exception {
        long id = issued();
        db.update("UPDATE offers SET offered_at=now()-interval '2 days', response_deadline=now()-interval '1 day' WHERE id=?",id);
        respond(id,"accept").andExpect(status().isConflict());
        mvc.perform(put(ALL+"/"+id+"/deadline").header(AUTH,adminToken).contentType(APPLICATION_JSON)
                .content("{"+deadline(4)+"}")).andExpect(status().isConflict());
        mvc.perform(get(OWN+"?status=EXPIRED").header(AUTH,studentToken))
                .andExpect(jsonPath("$.content[0].status").value("EXPIRED"));
        mvc.perform(get(byDrive+"/stats").header(AUTH,adminToken)).andExpect(jsonPath("$.expired").value(1));
        assertTrue(service.expireNext());
        entities.clear();
        assertEquals(2,countEvents(id));
        assertEquals(1,db.queryForObject("""
                SELECT count(*) FROM audit_logs WHERE entity_type='OFFER' AND entity_id=? AND user_id IS NULL
                AND details->'previous'->>'status'='OFFERED' AND action='OFFER_EXPIRED'
                """,Integer.class,id));
        mvc.perform(get(OWN+"/"+id).header(AUTH,studentToken)).andExpect(jsonPath("$.expiredAt").isNotEmpty());
        assertEquals(1,db.queryForObject("SELECT count(*) FROM notifications WHERE drive_id=? AND notification_type='OFFER_EXPIRED'",
                Integer.class,drive));
    }

    @Test
    void rejectInvalidPackagesAndDeadline() throws Exception {
        for (String terms : new String[]{"\"ctcLpa\":null","\"ctcLpa\":-1","\"ctcLpa\":5.111",
                "\"ctcLpa\":8,\"monthlyStipend\":1000"}) {
            create(terms).andExpect(status().isBadRequest());
        }
        mvc.perform(post(issue).header(AUTH,adminToken).contentType(APPLICATION_JSON)
                .content("{\"ctcLpa\":9,"+deadline(-1)+"}")).andExpect(status().isBadRequest());
    }

    @Test
    void internshipStipendDoesNotCountAsPlacement() throws Exception {
        db.update("UPDATE drives SET drive_type='INTERNSHIP',ctc_lpa=NULL WHERE id=?",drive);
        create("\"ctcLpa\":9").andExpect(status().isBadRequest());
        create("\"monthlyStipend\":15000").andExpect(status().isCreated());
        mvc.perform(get(SUMMARY).header(AUTH,studentToken)).andExpect(jsonPath("$.totalOffers").value(1))
                .andExpect(jsonPath("$.placementPolicyThresholdLpa").doesNotExist());
    }

    @Test
    void selectionAndDriveStateRequired() throws Exception {
        db.update("UPDATE applications SET status='SHORTLISTED' WHERE id=?",app);
        create("\"ctcLpa\":9").andExpect(status().isConflict());
        entities.clear();
        db.update("UPDATE applications SET status='SELECTED' WHERE id=?",app);
        db.update("UPDATE drives SET status='CANCELLED' WHERE id=?",drive);
        create("\"ctcLpa\":9").andExpect(status().isConflict());
    }

    @Test
    void filtersReportsAndSafeExport() throws Exception {
        long id = issued();
        mvc.perform(get(ALL+"/"+id).header(AUTH,adminToken)).andExpect(jsonPath("$.applicationId").value(app));
        mvc.perform(get(ALL+"?search=sharma&sortBy=fullName&size=1&driveId="+drive).header(AUTH,adminToken))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(OWN+"?sortBy=companyName&offerType=INTERNSHIP").header(AUTH,studentToken))
                .andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get(ALL+"?size=101").header(AUTH,adminToken)).andExpect(status().isBadRequest());
        mvc.perform(get(ALL+"/stats").header(AUTH,adminToken)).andExpect(status().isOk());
        mvc.perform(get(byDrive+"/stats").header(AUTH,adminToken)).andExpect(jsonPath("$.averageCtcLpa").value(8.5))
                .andExpect(jsonPath("$.uniqueStudentsWithOffers").value(1));
        mvc.perform(get(ALL+"/export?driveId="+drive).header(AUTH,adminToken))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("'="+key)));
    }

    @Test
    void ownershipAndRecruiterAssignment() throws Exception {
        long id = issued();
        var other = token(user(Role.STUDENT));
        mvc.perform(get(OWN+"/"+id).header(AUTH,other)).andExpect(status().isNotFound());
        mvc.perform(put(OWN+"/"+id+"/accept").header(AUTH,other)).andExpect(status().isNotFound());
        mvc.perform(get(ALL)).andExpect(status().isUnauthorized());
        mvc.perform(get(ALL).header(AUTH,studentToken)).andExpect(status().isForbidden());
        var r = user(Role.COMPANY_RECRUITER);
        var jwt = token(r);
        mvc.perform(get(byDrive).header(AUTH,jwt)).andExpect(status().isForbidden());
        long profile = db.queryForObject("INSERT INTO recruiter_profiles(user_id,company_id) VALUES (?,?) RETURNING id",
                Long.class,r.getId(),company);
        db.update("INSERT INTO drive_recruiters(drive_id,recruiter_id,company_id) VALUES (?,?,?)",drive,profile,company);
        mvc.perform(get(byDrive).header(AUTH,jwt)).andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].remarks").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.content[0].declineReason").doesNotHaveJsonPath());
        mvc.perform(get(ALL+"/export").header(AUTH,jwt)).andExpect(status().isForbidden());
    }
}
