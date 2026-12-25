package com.pdms.application.repository;

import com.pdms.application.dto.ApplicationStatsResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ApplicationReportRepository {
    private final JdbcTemplate db;

    public ApplicationReportRepository(JdbcTemplate db) {
        this.db = db;
    }

    public boolean assigned(long userId, long driveId) {
        return db.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM drive_recruiters dr
                    JOIN recruiter_profiles rp ON rp.id = dr.recruiter_id
                    WHERE rp.user_id = ? AND dr.drive_id = ?
                )
                """, Boolean.class, userId, driveId);
    }

    public ApplicationStatsResponse statistics(long driveId) {
        return db.queryForObject("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE status='APPLIED') AS applied,
                       count(*) FILTER (WHERE status='WITHDRAWN') AS withdrawn,
                       count(*) FILTER (WHERE status='SHORTLISTED') AS shortlisted,
                       count(*) FILTER (WHERE status='SELECTED') AS selected,
                       count(*) FILTER (WHERE status='REJECTED') AS rejected
                FROM applications WHERE drive_id=?
                """, (rs, i) -> new ApplicationStatsResponse(driveId, rs.getLong("total"),
                rs.getLong("applied"), rs.getLong("withdrawn"), rs.getLong("shortlisted"),
                rs.getLong("selected"), rs.getLong("rejected"), rs.getLong("total") - rs.getLong("withdrawn")),
                driveId);
    }
}
