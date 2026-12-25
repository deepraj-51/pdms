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

    private int auditCount() {
        return db.queryForObject("SELECT count(*) FROM audit_logs WHERE user_id=?", Integer.class, account.getId());
    }

    @Test
    void failedEnqueueRollsBackFlushedApplicationAndAudit() {
        doThrow(new IllegalStateException("queue unavailable")).when(outbox)
                .enqueueApplication(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
        assertThrows(jakarta.servlet.ServletException.class, () -> mvc.perform(post(path).header(AUTH, studentToken)));
        verify(outbox).enqueueApplication(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
        assertEquals(0, auditCount());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM applications WHERE drive_id=?", Integer.class, drive));
    }
}
