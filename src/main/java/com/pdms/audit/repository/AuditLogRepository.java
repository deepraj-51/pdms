package com.pdms.audit.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogRepository {
    private final JdbcTemplate jdbc;

    public AuditLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void directoryChange(long actor, String type, long id, String action, String details) {
        jdbc.update("""
                INSERT INTO audit_logs(user_id, entity_type, entity_id, action, details)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb))
                """, actor, type, id, action, details);
    }

    public void accountEvent(Long actor, long target, String action) {
        jdbc.update("""
                INSERT INTO audit_logs(user_id, action, entity_type, entity_id)
                VALUES (?, ?, 'USER', ?)
                """, actor, action, target);
    }

    public void branchChange(long actor, long branch, String action, String details) {
        jdbc.update("""
                INSERT INTO audit_logs(user_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'BRANCH', ?, CAST(? AS jsonb))
                """, actor, action, branch, details);
    }

    public void reportExport(long actor, long reportId, String details) {
        jdbc.update("""
                INSERT INTO audit_logs(user_id,action,entity_type,entity_id,details)
                VALUES (?,'REPORT_EXPORTED','REPORT',?,CAST(? AS jsonb))
                """,actor,reportId,details);
    }

    public long offerChange(Long actor, long offer, String action, String details) {
        return jdbc.queryForObject("""
                INSERT INTO audit_logs(user_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'OFFER', ?, CAST(? AS jsonb)) RETURNING id
                """, Long.class, actor, action, offer, details);
    }

    public void roundChange(long actor, long round, String action, String details) {
        jdbc.update("""
                INSERT INTO audit_logs(user_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'ROUND', ?, CAST(? AS jsonb))
                """, actor, action, round, details);
    }

    public void insertAcademicChange(Long actorId, Long studentId, String details) {
        jdbc.update("""
                INSERT INTO audit_logs (user_id, action, entity_type, entity_id, details)
                VALUES (?, 'STUDENT_ACADEMICS_UPDATED', 'STUDENT', ?, CAST(? AS jsonb))
                """, actorId, studentId, details);
    }

    public void insertVerification(Long verifierId, Long studentId, String details) {
        jdbc.update("""
                INSERT INTO audit_logs (user_id, action, entity_type, entity_id, details)
                VALUES (?, 'STUDENT_VERIFIED', 'STUDENT', ?, CAST(? AS jsonb))
                """, verifierId, studentId, details);
    }

    public void insertDriveChange(Long actorId, Long driveId, String action, String details) {
        jdbc.update("""
                INSERT INTO audit_logs (user_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'DRIVE', ?, CAST(? AS jsonb))
                """, actorId, action, driveId, details);
    }

    public long insertApplicationChange(Long actorId, Long applicationId, String action, String details) {
        return jdbc.queryForObject("""
                INSERT INTO audit_logs (user_id, action, entity_type, entity_id, details)
                VALUES (?, ?, 'APPLICATION', ?, CAST(? AS jsonb)) RETURNING id
                """, Long.class, actorId, action, applicationId, details);
    }
}
