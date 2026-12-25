package com.pdms.report.repository;

import com.pdms.common.exception.ResourceNotFoundException;
import com.pdms.report.dto.ReportDtos.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;

import java.sql.*;
import java.util.List;

@Repository
public class PersonalDashboardRepository {
    private final JdbcTemplate db;

    public PersonalDashboardRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Applications applications(long user) {
        return db.queryForObject("""
                SELECT count(*) AS total, count(*) FILTER (WHERE status='APPLIED') AS applied,
                       count(*) FILTER (WHERE status='SHORTLISTED') AS shortlisted,
                       count(*) FILTER (WHERE status='SELECTED') AS selected,
                       count(*) FILTER (WHERE status='REJECTED') AS rejected,
                       count(*) FILTER (WHERE status='WITHDRAWN') AS withdrawn
                FROM applications a JOIN students s ON a.student_id=s.id WHERE s.user_id=?
                """,DataClassRowMapper.newInstance(Applications.class),user);
    }

    public List<Activity> recent(long user) {
        return db.query("""
                SELECT a.id,d.job_role,a.status,a.updated_at FROM applications a JOIN students s ON s.id=a.student_id
                JOIN drives d ON d.id=a.drive_id WHERE s.user_id=? ORDER BY a.updated_at DESC,a.id DESC LIMIT 5
                """,(rs,i) -> new Activity(rs.getLong(1),rs.getString(2),rs.getString(3),
                rs.getTimestamp(4).toInstant()),user);
    }

    public List<Pending> pending(long user) {
        return db.query("""
                SELECT o.id,c.name,o.response_deadline FROM offers o JOIN applications a ON a.id=o.application_id
                JOIN students s ON s.id=a.student_id JOIN drives d ON d.id=a.drive_id JOIN companies c ON c.id=d.company_id
                WHERE s.user_id=? AND o.status='OFFERED' AND o.response_deadline>transaction_timestamp()
                ORDER BY o.response_deadline,o.id LIMIT 5
                """,(rs,i) -> new Pending(rs.getLong(1),rs.getString(2),rs.getTimestamp(3).toInstant()),user);
    }

    private ActiveRound active(ResultSet rs,int row) throws SQLException {
        var time = rs.getTimestamp(5);
        return new ActiveRound(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),
                time==null ? null : time.toInstant());
    }

    public List<ActiveRound> participating(long user) {
        return db.query("""
                SELECT r.id,d.id,r.name,d.job_role,r.scheduled_at FROM rounds r JOIN drives d ON d.id=r.drive_id
                JOIN round_candidates rc ON rc.round_id=r.id JOIN applications a ON a.id=rc.application_id
                JOIN students s ON s.id=a.student_id
                WHERE s.user_id=? AND r.status='IN_PROGRESS' AND d.status='CLOSED'
                ORDER BY r.scheduled_at,r.id LIMIT 5
                """,this::active,user);
    }

    private static final String ASSIGNED = """
            WITH assigned AS (
                SELECT d.id,d.job_role,d.status,d.deadline FROM drives d
                JOIN drive_recruiters dr ON dr.drive_id=d.id JOIN recruiter_profiles p ON p.id=dr.recruiter_id
                WHERE p.user_id=?
            )
            """;

    private record Counts(long drives, long active, long applicants, long shortlisted, long selected, long offers,
                          long accepted, java.math.BigDecimal rate, long pending) {}

    public RecruiterDashboard recruiter(long user) {
        String company = db.query("""
                SELECT c.name FROM companies c JOIN recruiter_profiles p ON p.company_id=c.id WHERE p.user_id=?
                """,(rs,i) -> rs.getString(1),user).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found"));
        var counts = db.queryForObject(ASSIGNED + """
                SELECT (SELECT count(*) FROM assigned) AS drives,
                    (SELECT count(*) FROM assigned WHERE status='OPEN' AND deadline>transaction_timestamp()) AS active,
                    count(*) AS applicants,count(*) FILTER (WHERE a.status='SHORTLISTED') AS shortlisted,
                    count(*) FILTER (WHERE a.status='SELECTED') AS selected,count(o.id) AS offers,
                    count(*) FILTER (WHERE o.status='ACCEPTED') AS accepted,
                    coalesce(round(100.0*count(*) FILTER (WHERE o.status='ACCEPTED')/nullif(count(o.id),0),2),0) AS rate,
                    (SELECT count(*) FROM assigned d JOIN rounds r ON r.drive_id=d.id
                     JOIN round_candidates rc ON rc.round_id=r.id
                     LEFT JOIN round_results rr ON rr.round_id=r.id AND rr.application_id=rc.application_id
                     WHERE r.status='IN_PROGRESS' AND d.status='CLOSED' AND rr.id IS NULL) AS pending
                FROM assigned d JOIN applications a ON a.drive_id=d.id LEFT JOIN offers o ON o.application_id=a.id
                WHERE a.status<>'WITHDRAWN'
                """,DataClassRowMapper.newInstance(Counts.class),user);
        var rows = db.query(ASSIGNED + """
                SELECT d.id AS drive_id,d.job_role,d.status,count(a.id) AS applicants,
                    count(*) FILTER (WHERE a.status='SELECTED') AS selected,count(o.id) AS offers,
                    count(*) FILTER (WHERE o.status='ACCEPTED') AS accepted
                FROM assigned d LEFT JOIN applications a ON a.drive_id=d.id AND a.status<>'WITHDRAWN'
                LEFT JOIN offers o ON o.application_id=a.id GROUP BY d.id,d.job_role,d.status ORDER BY d.id DESC
                """,DataClassRowMapper.newInstance(Assigned.class),user);
        var rounds = db.query(ASSIGNED + """
                SELECT r.id,d.id,r.name,d.job_role,r.scheduled_at FROM assigned d JOIN rounds r ON r.drive_id=d.id
                WHERE d.status='CLOSED' AND r.status='IN_PROGRESS' ORDER BY r.scheduled_at,r.id
                """,this::active,user);
        return new RecruiterDashboard(company,counts.drives(),counts.active(),counts.applicants(),counts.shortlisted(),
                counts.selected(),counts.offers(),counts.accepted(),counts.rate(),counts.pending(),rows,rounds);
    }
}
