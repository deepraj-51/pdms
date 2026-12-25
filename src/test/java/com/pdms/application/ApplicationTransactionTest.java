package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.notification.repository.NotificationOutbox;
import org.junit.jupiter.api.AfterEach;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.*;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ApplicationTransactionTest extends ApplicationFixture {
    // Requests commit on separate connections. Never publish test messages to the live queue.
    @MockitoBean NotificationOutbox outbox;
    @Autowired TransactionTemplate transactions;

    @AfterEach
    void cleanup() {
        transactions.executeWithoutResult(tx -> {
            db.update("""
                    DELETE FROM audit_logs WHERE entity_type='OFFER' AND entity_id IN
                    (SELECT o.id FROM offers o JOIN applications a ON o.application_id=a.id WHERE a.drive_id=?)
                    """,drive);
            db.update("DELETE FROM offers WHERE application_id IN (SELECT id FROM applications WHERE drive_id=?)",drive);
            db.update("DELETE FROM audit_logs WHERE entity_type='ROUND' AND entity_id IN (SELECT id FROM rounds WHERE drive_id=?)", drive);
            db.update("DELETE FROM audit_logs WHERE entity_type='APPLICATION' AND entity_id IN (SELECT id FROM applications WHERE drive_id=?)", drive);
            db.update("DELETE FROM rounds WHERE drive_id=?", drive);
            db.update("DELETE FROM audit_logs WHERE user_id=? AND entity_type='APPLICATION'", account.getId());
            db.update("DELETE FROM applications WHERE drive_id=?", drive);
            db.update("DELETE FROM drive_branches WHERE drive_id=?", drive);
            db.update("DELETE FROM drives WHERE id=?", drive);
            db.update("DELETE FROM students WHERE id=?", student);
            db.update("DELETE FROM companies WHERE id=?", company);
            db.update("DELETE FROM branches WHERE id=?", branch);
            db.update("DELETE FROM users WHERE id IN (?,?)", admin.getId(), account.getId());
        });
    }

    private List<Integer> race(Callable<Integer> request) throws Exception {
        var barrier = new CyclicBarrier(2);
        Callable<Integer> run = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return request.call();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(run);
            var b = pool.submit(run);
            return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)).stream().sorted().toList();
        }
    }

    @Test
    void parallelRequestsOnlyRecordOneChangePerTransition() throws Exception {
        Callable<Integer> apply = () -> mvc.perform(post(path).header(AUTH, studentToken))
                .andReturn().getResponse().getStatus();
        assertEquals(List.of(201, 409), race(apply));
        long id = db.queryForObject("SELECT id FROM applications WHERE drive_id=?", Long.class, drive);
        assertEquals(List.of(200, 200), race(() -> mvc.perform(put(APP + id + "/withdraw").header(AUTH, studentToken))
                .andReturn().getResponse().getStatus()));
        assertEquals(List.of(200, 409), race(apply));
        assertEquals(3, auditCount());
        verify(outbox, times(3)).enqueueApplication(anyLong(), eq(account.getId()), eq(drive),
                anyString(), anyString(), anyString());
    }

    private String selectedApplication() {
        db.update("UPDATE drives SET status='CLOSED' WHERE id=?", drive);
        long app = db.queryForObject("INSERT INTO applications(student_id,drive_id,status) VALUES (?,?,'SELECTED') RETURNING id",
                Long.class,student,drive);
        return APP+app+"/offer";
    }

    private int issue(String url) throws Exception {
        String payload = "{\"ctcLpa\":10,\"responseDeadline\":\""+java.time.Instant.now().plusSeconds(3600)+"\"}";
        return mvc.perform(post(url).header(AUTH,adminToken).contentType("application/json").content(payload))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void racingOfferCreationAndOppositeDecisionsHaveOneWinnerEach() throws Exception {
        String url = selectedApplication();
        assertEquals(List.of(201,409),race(() -> issue(url)));
        long id = db.queryForObject("""
                SELECT o.id FROM offers o JOIN applications a ON a.id=o.application_id WHERE a.drive_id=?
                """,Long.class,drive);
        var first = new java.util.concurrent.atomic.AtomicBoolean(true);
        assertEquals(List.of(200,409),race(() -> {
            String action = first.getAndSet(false) ? "accept" : "decline";
            return mvc.perform(put("/api/v1/students/me/offers/"+id+"/"+action).header(AUTH,studentToken))
                    .andReturn().getResponse().getStatus();
        }));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type='OFFER' AND entity_id=?",
                Integer.class,id));
        verify(outbox,times(3)).enqueueOffer(anyLong(),anyLong(),eq(drive),anyString(),anyString());
    }

    @Test
    void failedOfferNotificationRollsBackOfferAndAudit() throws Exception {
        String url = selectedApplication();
        doThrow(new IllegalStateException("offline")).when(outbox)
                .enqueueOffer(anyLong(),anyLong(),anyLong(),anyString(),anyString());
        assertEquals(500,issue(url));
        verify(outbox).enqueueOffer(anyLong(),anyLong(),anyLong(),anyString(),anyString());
        assertEquals(0,db.queryForObject("""
                SELECT count(*) FROM offers o JOIN applications a ON a.id=o.application_id WHERE a.drive_id=?
                """,Integer.class,drive));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM audit_logs WHERE user_id=?",Integer.class,admin.getId()));
    }

    @Test
    void applicationWaitsForCommittedOfferBeforeEvaluatingPolicy() throws Exception {
        String url = selectedApplication();
        long next = drive("Next","OPEN","19");
        var pending = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        doAnswer(call -> {
            pending.countDown();
            assertTrue(commit.await(10, TimeUnit.SECONDS));
            return null;
        }).when(outbox).enqueueOffer(anyLong(),anyLong(),eq(drive),eq("OFFER_CREATED"),anyString());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var issuing = pool.submit(() -> issue(url));
            assertTrue(pending.await(10, TimeUnit.SECONDS));
            var applying = pool.submit(() -> mvc.perform(post("/api/v1/drives/"+next+"/applications")
                    .header(AUTH,studentToken)).andReturn().getResponse());
            try {
                assertThrows(TimeoutException.class, () -> applying.get(250,TimeUnit.MILLISECONDS));
            } finally {
                commit.countDown();
            }
            assertEquals(201,issuing.get(10,TimeUnit.SECONDS));
            var response = applying.get(10,TimeUnit.SECONDS);
            assertEquals(409,response.getStatus());
            assertTrue(response.getContentAsString().contains("PLACEMENT_POLICY_FAILED"));
        } finally {
            db.update("DELETE FROM applications WHERE drive_id=?",next);
            db.update("DELETE FROM drive_branches WHERE drive_id=?",next);
            db.update("DELETE FROM drives WHERE id=?",next);
        }
    }

    private String pendingPublication() {
        db.update("UPDATE drives SET status='CLOSED' WHERE id=?", drive);
        long app = db.queryForObject("INSERT INTO applications(student_id,drive_id) VALUES (?,?) RETURNING id",
                Long.class, student, drive);
        long id = db.queryForObject("""
                INSERT INTO rounds(drive_id,name,seq_no,status,scheduled_at,started_at)
                VALUES (?,'Interview',1,'IN_PROGRESS',now(),now()) RETURNING id
                """, Long.class,drive);
        db.update("INSERT INTO round_candidates(round_id,application_id,drive_id) VALUES (?,?,?)",id,app,drive);
        db.update("""
                INSERT INTO round_results(round_id,application_id,drive_id,result,updated_by_user_id)
                VALUES (?,?,?,'PASSED',?)
                """,id,app,drive,admin.getId());
        return "/api/v1/rounds/"+id+"/publish";
    }

    @Test
    void concurrentPublicationOnlySendsOneDecision() throws Exception {
        String url = pendingPublication();
        assertEquals(List.of(200,409), race(() -> mvc.perform(put(url).header(AUTH,adminToken))
                .andReturn().getResponse().getStatus()));
        verify(outbox).enqueueRound(anyLong(),eq(account.getId()),eq(drive),eq("ROUND_SELECTED"),anyString());
        assertEquals("SELECTED",db.queryForObject("SELECT status FROM applications WHERE drive_id=?",String.class,drive));
    }

    @Test
    void publicationRollsBackWhenQueueUnavailable() throws Exception {
        String url = pendingPublication();
        doThrow(new IllegalStateException("queue unavailable")).when(outbox)
                .enqueueRound(anyLong(),anyLong(),anyLong(),anyString(),anyString());
        mvc.perform(put(url).header(AUTH,adminToken)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Unexpected server error"));
        verify(outbox).enqueueRound(anyLong(),anyLong(),anyLong(),anyString(),anyString());
        assertEquals("IN_PROGRESS",db.queryForObject("SELECT status FROM rounds WHERE drive_id=?",String.class,drive));
        assertEquals("APPLIED",db.queryForObject("SELECT status FROM applications WHERE drive_id=?",String.class,drive));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM audit_logs WHERE user_id=?",Integer.class,admin.getId()));
    }

    private int auditCount() {
        return db.queryForObject("SELECT count(*) FROM audit_logs WHERE user_id=?", Integer.class, account.getId());
    }

    @Test
    void failedEnqueueRollsBackFlushedApplicationAndAudit() throws Exception {
        doThrow(new IllegalStateException("queue unavailable")).when(outbox)
                .enqueueApplication(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
        mvc.perform(post(path).header(AUTH, studentToken)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(outbox).enqueueApplication(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
        assertEquals(0, auditCount());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM applications WHERE drive_id=?", Integer.class, drive));
    }
}
