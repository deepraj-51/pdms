package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.user.entity.Role;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class ApplicationControllerTest extends ApplicationFixture {
    private long submit() throws Exception {
        mvc.perform(post(path).header(AUTH, studentToken)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPLIED"));
        entities.clear();
        return db.queryForObject("SELECT id FROM applications WHERE drive_id=?", Long.class, drive);
    }

    @Test
    void lifecyclePreservesIdentityAndRecordsOnlyChanges() throws Exception {
        long id = submit();
        mvc.perform(post(path).header(AUTH, studentToken)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reasons[0].code").value("ALREADY_APPLIED"));
        for (int i = 0; i < 2; i++) {
            entities.clear();
            mvc.perform(put(APP + id + "/withdraw").header(AUTH, studentToken)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.withdrawnAt").isNotEmpty());
        }
        entities.clear();
        mvc.perform(get(path + "/stats").header(AUTH, adminToken)).andExpect(jsonPath("$.withdrawn").value(1));
        mvc.perform(get(path + "/export").header(AUTH, adminToken))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(key))));
        mvc.perform(get(path + "/export?status=WITHDRAWN").header(AUTH, adminToken))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("'=" + key)));
        mvc.perform(post(path).header(AUTH, studentToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.status").value("APPLIED"));
        assertEquals(3, db.queryForObject("""
                SELECT count(*) FROM audit_logs a JOIN notifications n ON n.idempotency_key='application-audit-'||a.id
                WHERE a.entity_type='APPLICATION' AND a.entity_id=? AND a.user_id=? AND n.status='PENDING'
                  AND n.notification_type=a.action AND n.user_id=a.user_id AND n.drive_id=?
                """, Integer.class, id, account.getId(), drive));
    }

    @Test
    void viewsAndFilters() throws Exception {
        long id = submit();
        mvc.perform(get(MINE + "?search=devel&size=1").header(AUTH, studentToken))
                .andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(get(MINE + "/" + id).header(AUTH, studentToken)).andExpect(status().isOk());
        mvc.perform(get(APP + id).header(AUTH, adminToken)).andExpect(jsonPath("$.email").value(account.getEmail()));
        mvc.perform(get(path + "?sortBy=cgpa&search=sharma&branchCode=" + code).header(AUTH, adminToken))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(path + "?page=1&size=1").header(AUTH, adminToken)).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get(path + "?size=101").header(AUTH, adminToken)).andExpect(status().isBadRequest());
        mvc.perform(get(path + "/export").header(AUTH, adminToken))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"Sharma, Rahul\"")));
    }

    @Test
    void restrictedToOwnerAndAuthorizedRoles() throws Exception {
        long id = submit();
        var other = user(Role.STUDENT);
        db.update("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs)
                VALUES (?,?,'Other',?,2028,7,0)
                """, other.getId(), "B"+key, branch);
        mvc.perform(get(MINE + "/" + id).header(AUTH, token(other))).andExpect(status().isNotFound());
        mvc.perform(put(APP + id + "/withdraw").header(AUTH, token(other))).andExpect(status().isNotFound());
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).header(AUTH, adminToken)).andExpect(status().isForbidden());
        mvc.perform(get(APP + id).header(AUTH, studentToken)).andExpect(status().isForbidden());
    }

    @Test
    void recruiterRequiresAssignmentAndCannotInferPrivateFields() throws Exception {
        long id = submit();
        var recruiter = user(Role.COMPANY_RECRUITER);
        String jwt = token(recruiter);
        long profile = db.queryForObject("INSERT INTO recruiter_profiles(user_id,company_id) VALUES (?,?) RETURNING id",
                Long.class, recruiter.getId(), company);
        mvc.perform(get(path).header(AUTH, jwt)).andExpect(status().isForbidden());
        db.update("INSERT INTO drive_recruiters(drive_id,recruiter_id,company_id) VALUES (?,?,?)", drive, profile, company);
        mvc.perform(get(path).header(AUTH, jwt)).andExpect(jsonPath("$.content[0].applicationId").value(id))
                .andExpect(jsonPath("$.content[0].email").doesNotExist())
                .andExpect(jsonPath("$.content[0].cgpa").doesNotExist());
        mvc.perform(get(path + "?search=example.invalid").header(AUTH, jwt)).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get(path + "?sortBy=cgpa").header(AUTH, jwt)).andExpect(status().isBadRequest());
        mvc.perform(get(path + "/export").header(AUTH, jwt)).andExpect(status().isForbidden());
        mvc.perform(put(APP + id + "/withdraw").header(AUTH, studentToken)).andExpect(status().isOk());
        mvc.perform(get(path + "?status=WITHDRAWN").header(AUTH, jwt)).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void withdrawalSurvivesAcademicChangeButReapplicationIsRechecked() throws Exception {
        long id = submit();
        db.update("UPDATE students SET cgpa=5,backlogs=3 WHERE id=?", student);
        mvc.perform(put(APP + id + "/withdraw").header(AUTH, studentToken)).andExpect(status().isOk());
        entities.clear();
        mvc.perform(post(path).header(AUTH, studentToken)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reasons.length()").value(2));
        assertEquals("WITHDRAWN", db.queryForObject("SELECT status FROM applications WHERE id=?", String.class, id));
    }

    @Test
    void missingExportUsesProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/drives/0/applications/export").header(AUTH, adminToken))
                .andExpect(status().isNotFound()).andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void staleRecruiterTokenCannotGainAdminAccess() throws Exception {
        var stale = "Bearer " + jwt.generateToken(new org.springframework.security.authentication.TestingAuthenticationToken(
                admin.getEmail(), null, "ROLE_COMPANY_RECRUITER"));
        mvc.perform(get(path).header(AUTH, stale)).andExpect(status().isForbidden());
    }

    @Test
    void deadlineBlocksWithdrawal() throws Exception {
        long id = submit();
        db.update("UPDATE drives SET deadline=now()-interval '1 second' WHERE id=?", drive);
        mvc.perform(put(APP + id + "/withdraw").header(AUTH, studentToken)).andExpect(status().isConflict());
    }
}
