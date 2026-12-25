package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.user.entity.Role;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.ResultActions;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class ReportingTest extends ApplicationFixture {
    private static final String DASH = "/api/v1/dashboard/";
    private static final String REPORTS = "/api/v1/reports/";
    private static final String P = REPORTS+"placements/";
    private static final String S = REPORTS+"students/";
    private final String scope = "?batchYear=2028&branchCode="+code;

    private ResultActions admin(String url) throws Exception {
        return mvc.perform(get(url).header(AUTH,adminToken));
    }

    private long another(int year) {
        var u = user(Role.STUDENT);
        return db.queryForObject("""
                INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs)
                VALUES (?,?,'Other',?,?,8,0) RETURNING id
                """,Long.class,u.getId(),"R"+u.getId(),branch,year);
    }

    private long application(long studentId,long driveId,String state) {
        return db.queryForObject("INSERT INTO applications(student_id,drive_id,status) VALUES (?,?,?) RETURNING id",
                Long.class,studentId,driveId,state);
    }

    private long offer(long studentId,Integer ctc,String state) {
        long d = drive("Engineer","COMPLETED","5");
        long app = application(studentId,d,"SELECTED");
        if (ctc==null) db.update("UPDATE drives SET drive_type='INTERNSHIP',ctc_lpa=NULL WHERE id=?",d);
        db.update("""
                INSERT INTO offers(application_id,offer_type,ctc_lpa,status,created_by_user_id,offered_at,response_deadline,
                                   responded_at,monthly_stipend)
                VALUES (?,?,?,?,?,now()-interval '3 days',
                        CASE WHEN ? THEN now()-interval '1 day' ELSE now()+interval '1 day' END,
                        CASE WHEN ? THEN now()-interval '2 days' END,?)
                """,app,ctc==null?"INTERNSHIP":"FULL_TIME",ctc,state,admin.getId(),
                state.equals("OFFERED"),!state.equals("OFFERED"),ctc==null?10000:null);
        return app;
    }

    @Test
    void highestAcceptedPackageCountsOnceAndInternshipIsSeparate() throws Exception {
        offer(student,4,"ACCEPTED");
        offer(student,8,"ACCEPTED");
        offer(student,20,"DECLINED");
        offer(student,25,"OFFERED");
        offer(another(2028),null,"ACCEPTED");
        another(2028);
        another(2029);
        admin(DASH+"admin"+scope).andExpect(status().isOk())
                .andExpect(jsonPath("$.students.total").value(3))
                .andExpect(jsonPath("$.students.placed").value(1))
                .andExpect(jsonPath("$.students.unplaced").value(2))
                .andExpect(jsonPath("$.students.placementPercentage").value(33.33))
                .andExpect(jsonPath("$.offers.accepted").value(3))
                .andExpect(jsonPath("$.offers.expired").value(1))
                .andExpect(jsonPath("$.packages.averageCtcLpa").value(8.0))
                .andExpect(jsonPath("$.packages.averageMonthlyStipend").value(10000.0));
        admin(P+"branches"+scope).andExpect(jsonPath("$[0].placed").value(1));
        admin(P+"companies"+scope).andExpect(jsonPath("$[0].offers").value(5))
                .andExpect(jsonPath("$[0].uniqueStudentsRecruited").value(2));
        admin(P+"trends?branchCode="+code).andExpect(jsonPath("$[1].batchYear").value(2029))
                .andExpect(jsonPath("$[1].placed").value(0));
        admin(S+"placed"+scope).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].ctcLpa").value(8.0));
        admin(S+"unplaced"+scope+"&sortBy=applications&size=1").andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].applications").value(0));
    }

    @Test
    void emptyBatchAndZeroPlacementBranch() throws Exception {
        admin(DASH+"admin?branchCode="+code+"&batchYear=2030").andExpect(jsonPath("$.students.total").value(0))
                .andExpect(jsonPath("$.students.placementPercentage").value(0))
                .andExpect(jsonPath("$.packages.medianCtcLpa").doesNotExist());
        admin(P+"branches"+scope).andExpect(jsonPath("$[0].unplaced").value(1));
        admin(P+"funnel"+scope).andExpect(jsonPath("$.offerToAcceptance").value(0));
        admin(P+"drives"+scope).andExpect(jsonPath("$[0].applications").value(0));
    }

    @Test
    void boundariesAndBothMedianSizes() throws Exception {
        offer(student,2,"ACCEPTED");
        for (int ctc : new int[]{3,5,10,15}) offer(another(2028),ctc,"ACCEPTED");
        admin(P+"packages"+scope).andExpect(jsonPath("$.summary.medianCtcLpa").value(5.0));
        offer(another(2028),20,"ACCEPTED");
        var response = admin(P+"packages"+scope).andExpect(jsonPath("$.summary.medianCtcLpa").value(7.5))
                .andExpect(jsonPath("$.distribution.length()").value(6));
        for (int i=0;i<6;i++) response.andExpect(jsonPath("$.distribution["+i+"].students").value(1));
    }

    @Test
    void studentsOnlySeeTheirOwnApplicationsAndEligibleDrives() throws Exception {
        offer(student,8,"ACCEPTED");
        offer(another(2028),25,"ACCEPTED");
        mvc.perform(get(DASH+"student").header(AUTH,studentToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.applications.total").value(1))
                .andExpect(jsonPath("$.offers.accepted").value(1))
                .andExpect(jsonPath("$.placement.placementPolicyThresholdLpa").value(15.0))
                .andExpect(jsonPath("$.opportunities.eligibleDrives").value(0));
    }

    @Test
    void multiplePublishedRoundsHaveOneFunnelEntryAndSingleRoundDoesNotImplyShortlist() throws Exception {
        long app = offer(student,9,"ACCEPTED");
        long other = offer(another(2028),10,"DECLINED");
        for (long id : new long[]{app,other}) {
            long d = db.queryForObject("SELECT drive_id FROM applications WHERE id=?",Long.class,id);
            int stages = id==app ? 3 : 1;
            for (int seq=1;seq<=stages;seq++) {
                long round = db.queryForObject("""
                        INSERT INTO rounds(drive_id,name,seq_no,status,started_at,completed_at,published_by_user_id)
                        VALUES (?,'Interview',?,'COMPLETED',now(),now(),?) RETURNING id
                        """,Long.class,d,seq,admin.getId());
                db.update("INSERT INTO round_candidates(round_id,application_id,drive_id) VALUES (?,?,?)",round,id,d);
                db.update("""
                        INSERT INTO round_results(round_id,application_id,drive_id,result,updated_by_user_id)
                        VALUES (?,?,?,'PASSED',?)
                        """,round,id,d,admin.getId());
            }
        }
        admin(P+"funnel"+scope).andExpect(jsonPath("$.applications").value(2))
                .andExpect(jsonPath("$.participated").value(2)).andExpect(jsonPath("$.shortlisted").value(1))
                .andExpect(jsonPath("$.selected").value(2)).andExpect(jsonPath("$.offers").value(2))
                .andExpect(jsonPath("$.offerToAcceptance").value(50.0));
    }

    @Test
    void submissionsAndDecisionsUseTheirOwnIndianCalendarMonth() throws Exception {
        long app = offer(student,8,"ACCEPTED");
        db.update("""
                UPDATE offers SET offered_at='2023-01-31T18:29Z',responded_at='2023-01-31T18:30Z',
                                  response_deadline='2023-02-01T20:00Z' WHERE application_id=?
                """,app);
        db.update("""
                INSERT INTO audit_logs(action,entity_type,entity_id,created_at)
                VALUES ('APPLICATION_CREATED','APPLICATION',?,'2023-01-01T10:00Z'),
                       ('APPLICATION_REACTIVATED','APPLICATION',?,'2023-01-02T10:00Z')
                """,app,app);
        admin(P+"monthly"+scope).andExpect(jsonPath("$[0].month").value("2023-01"))
                .andExpect(jsonPath("$[0].applications").value(2)).andExpect(jsonPath("$[0].offersIssued").value(1))
                .andExpect(jsonPath("$[1].month").value("2023-02")).andExpect(jsonPath("$[1].accepted").value(1));
    }

    @Test
    void allExportsAreAuditedAndIgnorePageLimits() throws Exception {
        offer(student,5,"ACCEPTED");
        offer(another(2028),7,"ACCEPTED");
        var csv = admin(S+"placed/export"+scope+"&size=1&page=5").andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition","attachment; filename=placed.csv"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("'="+key));
        assertTrue(csv.contains("\"Sharma, Rahul\""));
        assertEquals(3,csv.lines().count());
        admin(S+"unplaced/export"+scope+"&search=Sharma").andExpect(status().isOk());
        for (String report : new String[]{"branches","companies","packages","drives"})
            admin(P+report+"/export"+scope).andExpect(status().isOk());
        assertEquals(6,db.queryForObject("""
                SELECT count(DISTINCT entity_id) FROM audit_logs WHERE user_id=? AND action='REPORT_EXPORTED'
                AND details->'filters'->>'branchCode'=? AND details::text NOT LIKE '%Sharma%'
                """,Integer.class,admin.getId(),code));
    }

    @Test
    void enforceRolesAndValidationBeforeQueryingOrExporting() throws Exception {
        mvc.perform(get(DASH+"admin")).andExpect(status().isUnauthorized());
        for (var jwt : new String[]{studentToken,token(user(Role.COMPANY_RECRUITER))}) {
            for (var url : new String[]{DASH+"admin",P+"monthly",S+"placed",S+"unplaced/export"})
                mvc.perform(get(url).header(AUTH,jwt)).andExpect(status().isForbidden());
        }
        admin(DASH+"student").andExpect(status().isForbidden());
        admin(DASH+"recruiter").andExpect(status().isForbidden());
        admin(P+"branches?batchYear=1800").andExpect(status().isBadRequest());
        admin(S+"placed?size=101").andExpect(status().isBadRequest());
        admin(S+"unplaced?sortBy=password").andExpect(status().isBadRequest());
        admin(S+"unplaced"+scope+"&search=shar").andExpect(jsonPath("$.totalElements").value(1));
        admin(S+"unplaced"+scope+"&search=nomatch").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void recruiterScopeAndPendingResults() throws Exception {
        var r = user(Role.COMPANY_RECRUITER);
        long profile = db.queryForObject("INSERT INTO recruiter_profiles(user_id,company_id) VALUES (?,?) RETURNING id",
                Long.class,r.getId(),company);
        offer(student,12,"ACCEPTED");
        db.update("UPDATE drives SET status='CLOSED' WHERE id=?",drive);
        db.update("INSERT INTO drive_recruiters(drive_id,recruiter_id,company_id) VALUES (?,?,?)",drive,profile,company);
        long app = application(another(2028),drive,"APPLIED");
        long round = db.queryForObject("""
                INSERT INTO rounds(name,seq_no,drive_id,status,started_at,scheduled_at)
                VALUES ('Test',1,?,'IN_PROGRESS',now(),now()) RETURNING id
                """,Long.class,drive);
        db.update("INSERT INTO round_candidates(round_id,application_id,drive_id) VALUES (?,?,?)",round,app,drive);
        mvc.perform(get(DASH+"recruiter").header(AUTH,token(r))).andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedDrives").value(1)).andExpect(jsonPath("$.totalApplicants").value(1))
                .andExpect(jsonPath("$.offersIssued").value(0)).andExpect(jsonPath("$.pendingRoundResults").value(1))
                .andExpect(jsonPath("$.activeRounds[0].roundId").value(round));
    }
}
