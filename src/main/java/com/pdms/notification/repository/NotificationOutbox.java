package com.pdms.notification.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class NotificationOutbox {
    private final JdbcTemplate db;

    public NotificationOutbox(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueApplication(long eventId, long userId, long driveId, String type, String company, String role) {
        String subject = switch (type) {
            case "APPLICATION_CREATED" -> "Application submitted";
            case "APPLICATION_WITHDRAWN" -> "Application withdrawn";
            case "APPLICATION_REACTIVATED" -> "Application resubmitted";
            default -> throw new IllegalArgumentException("Unknown application event");
        };
        db.update("""
                INSERT INTO notifications (user_id, drive_id, notification_type, subject, body, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (idempotency_key) DO NOTHING
                """, userId, driveId, type, "PDMS - " + subject,
                subject + " for " + role + " at " + company + ".\nView your application history in PDMS.",
                "application-audit-" + eventId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueRound(long roundId, long userId, long driveId, String type, String body) {
        String subject = switch (type) {
            case "ROUND_STARTED" -> "Selection round started";
            case "ROUND_PASSED" -> "Round passed";
            case "ROUND_FAILED" -> "Round not cleared";
            case "ROUND_ABSENT" -> "Marked absent";
            case "ROUND_SELECTED" -> "Final selection";
            default -> throw new IllegalArgumentException("Unknown round event");
        };
        db.update("""
                INSERT INTO notifications (user_id, drive_id, notification_type, subject, body, idempotency_key)
                VALUES (?,?,?,?,?,?) ON CONFLICT (idempotency_key) DO NOTHING
                """, userId, driveId, type, "PDMS - " + subject, subject + "\n" + body,
                "round-" + roundId + "-" + userId + (type.equals("ROUND_STARTED") ? "-start" : "-result"));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueOffer(long event, long user, long drive, String type, String message) {
        String subject = switch (type) {
            case "OFFER_CREATED" -> "New placement offer";
            case "OFFER_ACCEPTED" -> "Offer accepted";
            case "OFFER_DECLINED" -> "Offer declined";
            case "OFFER_EXPIRED" -> "Offer expired";
            case "OFFER_DEADLINE_EXTENDED" -> "Offer deadline extended";
            default -> throw new IllegalArgumentException("Unknown offer event");
        };
        db.update("""
                INSERT INTO notifications(user_id,drive_id,notification_type,subject,body,idempotency_key)
                VALUES (?,?,?,?,?,?) ON CONFLICT (idempotency_key) DO NOTHING
                """, user, drive, type, "PDMS - " + subject, subject + "\n" + message,
                "offer-audit-" + event + "-" + user);
    }

    public record Delivery(long id, int attempt, String email, String subject, String body) {}

    // Each claim commits before SMTP. An expired lease can be reclaimed after a process crash.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Delivery> claim(int maxAttempts) {
        db.update("""
                UPDATE notifications SET status='FAILED', locked_at=NULL, last_error='Delivery lease expired'
                WHERE notification_type IN ('APPLICATION_CREATED','APPLICATION_WITHDRAWN','APPLICATION_REACTIVATED',
                            'ROUND_STARTED','ROUND_PASSED','ROUND_FAILED','ROUND_ABSENT','ROUND_SELECTED',
                            'OFFER_CREATED','OFFER_ACCEPTED','OFFER_DECLINED','OFFER_EXPIRED','OFFER_DEADLINE_EXTENDED')
                  AND status='PROCESSING' AND locked_at < now() - interval '5 minutes' AND attempts >= ?
                """, maxAttempts);
        return db.query("""
                WITH candidate AS (
                    SELECT n.id, u.email FROM notifications n JOIN users u ON u.id=n.user_id
                    WHERE n.notification_type IN ('APPLICATION_CREATED','APPLICATION_WITHDRAWN','APPLICATION_REACTIVATED',
                            'ROUND_STARTED','ROUND_PASSED','ROUND_FAILED','ROUND_ABSENT','ROUND_SELECTED',
                            'OFFER_CREATED','OFFER_ACCEPTED','OFFER_DECLINED','OFFER_EXPIRED','OFFER_DEADLINE_EXTENDED')
                      AND ((n.status='PENDING' AND n.available_at <= now())
                        OR (n.status='PROCESSING' AND n.locked_at < now() - interval '5 minutes'))
                      AND NOT EXISTS (
                          SELECT 1 FROM notifications earlier
                          WHERE earlier.user_id=n.user_id AND earlier.drive_id=n.drive_id AND earlier.id<n.id
                            AND earlier.status IN ('PENDING','PROCESSING')
                            AND earlier.notification_type IN ('APPLICATION_CREATED','APPLICATION_WITHDRAWN','APPLICATION_REACTIVATED',
                            'ROUND_STARTED','ROUND_PASSED','ROUND_FAILED','ROUND_ABSENT','ROUND_SELECTED',
                            'OFFER_CREATED','OFFER_ACCEPTED','OFFER_DECLINED','OFFER_EXPIRED','OFFER_DEADLINE_EXTENDED')
                      )
                    ORDER BY n.available_at, n.id LIMIT 1 FOR UPDATE OF n SKIP LOCKED
                )
                UPDATE notifications n SET status='PROCESSING', locked_at=now(), attempts=n.attempts+1
                FROM candidate c WHERE n.id=c.id
                RETURNING n.id,n.attempts,c.email,n.subject,n.body
                """, (rs, i) -> new Delivery(rs.getLong("id"), rs.getInt("attempts"),
                rs.getString("email"), rs.getString("subject"), rs.getString("body"))).stream().findFirst();
    }

    // The attempt number prevents a stale worker from completing a newer claim.
    public void sent(Delivery delivery) {
        db.update("""
                UPDATE notifications SET status='SENT', sent_at=clock_timestamp(), locked_at=NULL, last_error=NULL
                WHERE id=? AND status='PROCESSING' AND attempts=?
                """, delivery.id(), delivery.attempt());
    }

    public void failed(Delivery delivery, int maxAttempts) {
        int delaySeconds = 30 << Math.min(delivery.attempt() - 1, 6);
        db.update("""
                UPDATE notifications SET status=?, locked_at=NULL, last_error='SMTP delivery failed',
                    available_at=clock_timestamp() + ? * interval '1 second'
                WHERE id=? AND status='PROCESSING' AND attempts=?
                """, delivery.attempt() >= maxAttempts ? "FAILED" : "PENDING", delaySeconds,
                delivery.id(), delivery.attempt());
    }
}
