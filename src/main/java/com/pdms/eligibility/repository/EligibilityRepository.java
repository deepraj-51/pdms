package com.pdms.eligibility.repository;

import com.pdms.drive.entity.DriveStatus;
import com.pdms.drive.entity.DriveType;
import com.pdms.eligibility.domain.EligibilityContext.DriveFacts;
import com.pdms.eligibility.domain.EligibilityContext.StudentFacts;
import com.pdms.eligibility.dto.StudentDriveSearchRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Stream;

@Repository
public class EligibilityRepository {
    // Each join matches at most one row per drive due to the existing unique keys.
    private static final String FACTS = """
            SELECT d.id, c.name AS company_name, d.job_role, d.drive_type, d.ctc_lpa, d.status,
                   d.deadline, d.published_at IS NOT NULL AS published, db.branch_id IS NOT NULL AS allowed,
                   d.batch_year, d.min_cgpa, d.max_backlogs, d.apply_2n_minus_1_rule, a.status AS application_status
            FROM drives d JOIN companies c ON c.id = d.company_id
            LEFT JOIN drive_branches db ON db.drive_id = d.id AND db.branch_id = :branch
            LEFT JOIN applications a ON a.drive_id = d.id AND a.student_id = :student
            """;

    private static final String AVAILABLE = """
            WHERE d.status = 'OPEN' AND d.published_at IS NOT NULL AND d.deadline > :now
            """;

    private static final String SEARCH = """
            AND (strpos(lower(c.name), lower(:term)) > 0 OR strpos(lower(d.job_role), lower(:term)) > 0)
            """;

    private static final RowMapper<DriveFacts> MAPPER = (rs, index) -> new DriveFacts(
            rs.getLong("id"), rs.getString("company_name"), rs.getString("job_role"),
            DriveType.valueOf(rs.getString("drive_type")), rs.getBigDecimal("ctc_lpa"),
            DriveStatus.valueOf(rs.getString("status")), rs.getTimestamp("deadline").toInstant(),
            rs.getBoolean("published"), rs.getBoolean("allowed"), rs.getShort("batch_year"),
            rs.getBigDecimal("min_cgpa"), rs.getInt("max_backlogs"), rs.getBoolean("apply_2n_minus_1_rule"),
            rs.getString("application_status"));

    private final NamedParameterJdbcTemplate jdbc;

    public EligibilityRepository(DataSource dataSource) {
        // Use a PostgreSQL cursor for filtered scans without changing the shared template.
        var template = new JdbcTemplate(dataSource);
        template.setFetchSize(100);
        this.jdbc = new NamedParameterJdbcTemplate(template);
    }

    public BigDecimal highestOffer(long studentId) {
        // Offered, accepted and declined packages all count.
        return jdbc.queryForObject("""
                SELECT max(o.ctc_lpa) FROM offers o
                JOIN applications a ON a.id = o.application_id
                WHERE a.student_id = :student AND o.offer_type IN ('FULL_TIME', 'INTERN_PLUS_FTE')
                """, new MapSqlParameterSource("student", studentId), BigDecimal.class);
    }

    public Optional<DriveFacts> findDrive(StudentFacts student, long driveId) {
        return jdbc.query(FACTS + " WHERE d.id = :drive", params(student).addValue("drive", driveId), MAPPER)
                .stream().findFirst();
    }

    public long countAvailable(Instant now, String search) {
        return jdbc.queryForObject("SELECT count(*) FROM drives d JOIN companies c ON c.id = d.company_id "
                        + AVAILABLE + (search == null ? "" : SEARCH),
                new MapSqlParameterSource("now", Timestamp.from(now)).addValue("term", search), Long.class);
    }

    public Stream<DriveFacts> available(StudentFacts student, Instant now, StudentDriveSearchRequest request,
                                       Pageable page) {
        String sort = switch (request.sortBy()) {
            case "jobRole" -> "d.job_role";
            case "companyName" -> "c.name";
            case "deadline" -> "d.deadline";
            case "ctcLpa" -> "d.ctc_lpa";
            case "createdAt" -> "d.created_at";
            default -> "d.id";
        };
        String order = " ORDER BY " + sort + ("desc".equals(request.direction()) ? " DESC" : " ASC")
                + " NULLS LAST" + ("d.id".equals(sort) ? "" : ", d.id");
        var params = params(student).addValue("now", Timestamp.from(now));
        String sql = FACTS + AVAILABLE;
        if (request.search() != null) {
            sql += SEARCH;
            params.addValue("term", request.search());
        }
        sql += order;
        if (page.isPaged()) {
            sql += " LIMIT :limit OFFSET :offset";
            params.addValue("limit", page.getPageSize()).addValue("offset", page.getOffset());
        }
        return jdbc.queryForStream(sql, params, MAPPER);
    }

    private MapSqlParameterSource params(StudentFacts student) {
        return new MapSqlParameterSource("student", student.studentId()).addValue("branch", student.branchId());
    }
}
