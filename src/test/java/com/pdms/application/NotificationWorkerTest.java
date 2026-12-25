package com.pdms.application;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.pdms.notification.repository.NotificationOutbox;
import com.pdms.notification.worker.ApplicationEmailWorker;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Transactional
class NotificationWorkerTest extends ApplicationFixture {
    private final JavaMailSender mail = mock(JavaMailSender.class);
    private NotificationOutbox queue;
    private ApplicationEmailWorker worker;

    @BeforeEach
    void isolateQueue() {
        // Bypass REQUIRES_NEW only here so every query sees this connection's temporary queue.
        db.execute("CREATE TEMP TABLE notifications (LIKE public.notifications INCLUDING ALL) ON COMMIT DROP");
        queue = new NotificationOutbox(db);
        worker = new ApplicationEmailWorker(queue, mail, "sender@example.invalid");
        enqueue(1);
    }

    @Test
    void roundDeliveryFollowsApplicationAndDeduplicates() {
        for (int i=0; i<2; i++) queue.enqueueRound(2,account.getId(),drive,"ROUND_STARTED","Interview");
        queue.enqueueRound(2,account.getId(),drive,"ROUND_SELECTED","Interview");
        assertTrue(worker.processNext());
        assertTrue(worker.processNext());
        assertTrue(worker.processNext());
        assertFalse(worker.processNext());
        assertEquals(3,db.queryForObject("SELECT count(*) FROM notifications WHERE status='SENT'",Integer.class));
    }

    @Test
    void offerDecisionSentOncePerRecipient() {
        for (long recipient : new long[]{account.getId(),admin.getId(),admin.getId()})
            queue.enqueueOffer(1,recipient,drive,"OFFER_ACCEPTED","Test");
        while (worker.processNext()) {
            // Drain the temporary queue including the original application email.
        }
        assertEquals(2,db.queryForObject("""
                SELECT count(*) FROM notifications WHERE notification_type='OFFER_ACCEPTED' AND status='SENT'
                """,Integer.class));
    }

    private void enqueue(long id) {
        queue.enqueueApplication(id, account.getId(), drive, "APPLICATION_CREATED", "Lab", "Developer");
    }

    @Test
    void duplicateEventSentOnce() {
        enqueue(1);
        assertTrue(worker.processNext());
        assertFalse(worker.processNext());
        verify(mail).send(argThat((SimpleMailMessage m) -> m.getTo()[0].equals(account.getEmail())
                && m.getText().contains("Developer")));
        assertEquals("SENT", db.queryForObject("SELECT status FROM notifications WHERE sent_at IS NOT NULL", String.class));
    }

    @Test
    void retriesBackOffAndStopWithoutLeakingErrors() {
        doThrow(new MailSendException("private")).when(mail).send(any(SimpleMailMessage.class));
        for (int i = 1; i <= 5; i++) {
            assertTrue(worker.processNext());
            assertFalse(worker.processNext());
            assertEquals(i, db.queryForObject("""
                    SELECT attempts FROM notifications WHERE last_error='SMTP delivery failed'
                    AND available_at > now() AND locked_at IS NULL
                    """, Integer.class));
            db.update("UPDATE notifications SET available_at=now()");
        }
        assertFalse(worker.processNext());
        assertEquals("FAILED", db.queryForObject("SELECT status FROM notifications", String.class));
    }

    @Test
    void crashedClaimBlocksLaterEventsUntilRecovered() {
        enqueue(2);
        var first = queue.claim(5).orElseThrow();
        assertFalse(worker.processNext());
        db.update("UPDATE notifications SET locked_at=now()-interval '6 minutes' WHERE id=?", first.id());
        var second = queue.claim(5).orElseThrow();
        assertEquals(first.id(), second.id());
        queue.sent(first);
        assertFalse(worker.processNext());
        queue.sent(second);
        assertTrue(worker.processNext());
        assertFalse(worker.processNext());
    }
}
