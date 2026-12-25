package com.pdms.offer.repository;

import com.pdms.offer.dto.OfferDtos.Stats;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
public class OfferReports {
    private final JdbcTemplate db;

    public OfferReports(JdbcTemplate db) {
        this.db = db;
    }

    public record Totals(Stats stats, BigDecimal acceptedCtc) {}

    public Totals totals(Long user, Long drive) {
        return db.queryForObject("""
                WITH scoped AS (
                    SELECT a.student_id, o.ctc_lpa,
                        CASE WHEN o.status='OFFERED' AND o.response_deadline<=statement_timestamp()
                             THEN 'EXPIRED' ELSE o.status END AS state
                    FROM offers o JOIN applications a ON a.id=o.application_id
                    JOIN students s ON s.id=a.student_id
                    WHERE s.user_id=COALESCE(?,s.user_id) AND a.drive_id=COALESCE(?,a.drive_id)
                )
                SELECT count(*), count(*) FILTER (WHERE state='ACCEPTED'),
                    count(*) FILTER (WHERE state='DECLINED'), count(*) FILTER (WHERE state='OFFERED'),
                    count(*) FILTER (WHERE state='EXPIRED'), count(DISTINCT student_id),
                    count(DISTINCT student_id) FILTER (WHERE state='ACCEPTED'),
                    max(ctc_lpa), round(avg(ctc_lpa),2), max(ctc_lpa) FILTER (WHERE state='ACCEPTED')
                FROM scoped
                """, (rs,i) -> new Totals(new Stats(rs.getLong(1),rs.getLong(2),rs.getLong(3),
                rs.getLong(4),rs.getLong(5),rs.getLong(6),rs.getLong(7),rs.getBigDecimal(8),
                rs.getBigDecimal(9)),rs.getBigDecimal(10)),user,drive);
    }
}
