package com.pdms.round.repository;

import com.pdms.round.dto.RoundDtos.*;
import com.pdms.round.entity.Outcome;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public class Participants {
    private final JdbcTemplate db;

    public Participants(JdbcTemplate db) { this.db = db; }

    public void freeze(Details round, Long previousId) {
        if (previousId == null) {
            db.update("""
                    INSERT INTO round_candidates(round_id, drive_id, application_id)
                    SELECT ?, drive_id, id FROM applications WHERE drive_id=? AND status='APPLIED'
                    """, round.id(), round.driveId());
        } else {
            db.update("""
                    INSERT INTO round_candidates(round_id, drive_id, application_id)
                    SELECT ?, a.drive_id, a.id FROM applications a
                    JOIN round_results r ON r.application_id=a.id
                    WHERE a.drive_id=? AND a.status='SHORTLISTED' AND r.round_id=? AND r.result='PASSED'
                    """, round.id(), round.driveId(), previousId);
        }
    }

    public record Entry(Candidate candidate, long userId, String status, Outcome result) {
        public long id() { return candidate.applicationId(); }
    }

    public boolean contains(long round, long application) {
        return db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM round_candidates WHERE round_id=? AND application_id=?)
                """, Boolean.class, round, application);
    }

    public List<Entry> list(long round) {
        return db.query("""
                SELECT a.id, s.roll_no, s.full_name, s.user_id, a.status, r.result
                FROM round_candidates c JOIN applications a ON a.id=c.application_id
                JOIN students s ON s.id=a.student_id
                LEFT JOIN round_results r ON r.round_id=c.round_id AND r.application_id=c.application_id
                WHERE c.round_id=? ORDER BY a.id
                """, (rs, i) -> new Entry(new Candidate(rs.getLong(1), rs.getString(2), rs.getString(3)),
                rs.getLong(4), rs.getString(5), rs.getString(6)==null ? null : Outcome.valueOf(rs.getString(6))), round);
    }

    public List<Progress> mine(long user, Long application, Long round) {
        return db.query("""
                SELECT r.id, r.drive_id, r.name, r.seq_no, r.scheduled_at, r.venue, r.instructions,
                       r.status, r.started_at, r.completed_at,
                       CASE WHEN r.status='COMPLETED' THEN rr.result END AS published
                FROM round_candidates c JOIN rounds r ON r.id=c.round_id
                JOIN applications a ON c.application_id=a.id JOIN students s ON s.id=a.student_id
                LEFT JOIN round_results rr ON rr.round_id=r.id AND rr.application_id=a.id
                WHERE s.user_id=? AND (a.id=COALESCE(?,a.id)) AND (r.id=COALESCE(?,r.id))
                ORDER BY r.seq_no
                """, (rs, i) -> new Progress(new Details(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getInt(4), rs.getTimestamp(5).toInstant(), rs.getString(6), rs.getString(7),
                com.pdms.round.entity.RoundStatus.valueOf(rs.getString(8)), rs.getTimestamp(9).toInstant(),
                rs.getTimestamp(10)==null ? null : rs.getTimestamp(10).toInstant()),
                rs.getString(11)==null ? null : Outcome.valueOf(rs.getString(11))), user, application, round);
    }

    public void advance(long application, String previous, String updated) {
        int changed = db.update("UPDATE applications SET status=? WHERE id=? AND status=?",
                updated, application, previous);
        if (changed != 1) throw new com.pdms.common.exception.ConflictException("Candidate status changed");
    }
}
