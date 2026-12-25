package com.pdms.report.repository;

import com.pdms.common.dto.PageResponse;
import com.pdms.report.dto.ReportDtos.*;
import org.apache.commons.csv.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.io.*;
import java.sql.Types;
import java.util.List;

import static com.pdms.report.repository.ReportSql.*;

@Repository
public class ReportRepository {
    private final NamedParameterJdbcTemplate db;

    public ReportRepository(DataSource source) {
        var template = new JdbcTemplate(source);
        template.setFetchSize(500);
        db = new NamedParameterJdbcTemplate(template);
    }

    private MapSqlParameterSource params(Scope scope) {
        return new MapSqlParameterSource().addValue("year",scope.batchYear(),Types.INTEGER)
                .addValue("branch",scope.branchCode(),Types.VARCHAR);
    }

    private <T> T one(String sql, Scope scope, Class<T> type) {
        return db.queryForObject(sql,params(scope),DataClassRowMapper.newInstance(type));
    }

    private <T> List<T> rows(String sql, Scope scope, Class<T> type) {
        return db.query(sql,params(scope),DataClassRowMapper.newInstance(type));
    }

    public List<Branch> branches(Scope scope) { return rows(BRANCHES,scope,Branch.class); }
    public List<Trend> trends(Scope scope) { return rows(TRENDS,scope,Trend.class); }
    public List<Company> companies(Scope scope) { return rows(COMPANIES,scope,Company.class); }
    public List<Drive> drives(Scope scope) { return rows(DRIVES,scope,Drive.class); }

    private Compensation compensation(Scope scope) {
        return one(BASE + """
                SELECT max(ctc_lpa) AS highest_ctc_lpa, round(avg(ctc_lpa),2) AS average_ctc_lpa,
                       round(CAST(percentile_cont(0.5) WITHIN GROUP (ORDER BY ctc_lpa) AS numeric),2) AS median_ctc_lpa,
                       min(ctc_lpa) AS lowest_ctc_lpa,
                       (SELECT count(monthly_stipend) FROM pipeline WHERE decision='ACCEPTED') AS accepted_stipends,
                       (SELECT round(avg(monthly_stipend),2) FROM pipeline WHERE decision='ACCEPTED') AS average_monthly_stipend,
                       (SELECT max(monthly_stipend) FROM pipeline WHERE decision='ACCEPTED') AS highest_monthly_stipend
                FROM best
                """,scope,Compensation.class);
    }

    public Packages packages(Scope scope) {
        return new Packages(compensation(scope),rows(BUCKETS,scope,Bucket.class));
    }

    public AdminDashboard dashboard(Scope scope) {
        var students = one(BASE + """
                SELECT count(*) AS total, count(*) FILTER (WHERE is_verified) AS verified,
                       count(*) FILTER (WHERE NOT is_verified) AS unverified,
                       count(b.student_id) AS placed, count(*)-count(b.student_id) AS unplaced,
                       coalesce(round(100.0*count(b.student_id)/nullif(count(*),0),2),0) AS placement_percentage
                FROM cohort s LEFT JOIN best b ON s.id=b.student_id
                """,scope,Students.class);
        var recruitment = one(BASE + """
                SELECT count(DISTINCT company_id) AS participating_companies,count(*) AS total_drives,
                       count(*) FILTER (WHERE status='OPEN' AND deadline>transaction_timestamp()) AS active_drives,
                       count(*) FILTER (WHERE status='COMPLETED') AS completed_drives
                FROM campaigns
                """,scope,Recruitment.class);
        var offers = one(BASE + """
                SELECT count(offer_id) AS total, count(*) FILTER (WHERE decision='ACCEPTED') AS accepted,
                       count(*) FILTER (WHERE decision='DECLINED') AS declined,
                       count(*) FILTER (WHERE decision='OFFERED') AS pending,
                       count(*) FILTER (WHERE decision='EXPIRED') AS expired FROM pipeline
                """,scope,Offers.class);
        var deadlines = db.query(BASE + """
                SELECT id,company_name,job_role,deadline FROM campaigns
                WHERE status='OPEN' AND deadline>transaction_timestamp() ORDER BY deadline,id LIMIT 5
                """, params(scope), (rs,i) -> new Deadline(rs.getLong(1),rs.getString(2),rs.getString(3),
                rs.getTimestamp(4).toInstant()));
        return new AdminDashboard(scope.batchYear(),scope.branchCode(),students,recruitment,offers,
                compensation(scope),deadlines);
    }

    public Funnel funnel(Scope scope) {
        return one(PROGRESSION + """
                , counts AS (
                    SELECT count(*) AS applications, count(*) FILTER (WHERE participated) AS participated,
                           count(*) FILTER (WHERE shortlisted) AS shortlisted, count(*) FILTER (WHERE status='SELECTED') AS selected,
                           count(offer_id) AS offers, count(*) FILTER (WHERE decision='ACCEPTED') AS accepted
                    FROM outcomes
                )
                SELECT *,coalesce(round(100.0*selected/nullif(applications,0),2),0) AS application_to_selection,
                       coalesce(round(100.0*offers/nullif(selected,0),2),0) AS selection_to_offer,
                       coalesce(round(100.0*accepted/nullif(offers,0),2),0) AS offer_to_acceptance,
                       coalesce(round(100.0*accepted/nullif(applications,0),2),0) AS application_to_acceptance
                FROM counts
                """,scope,Funnel.class);
    }

    public List<Month> monthly(Scope scope) {
        // Reapplication overwrites applied_at. Recover every submission from the audit trail when present.
        return rows(BASE + """
                , submissions AS (
                    SELECT a.entity_id, a.created_at FROM audit_logs a JOIN pipeline p ON p.application_id=a.entity_id
                    WHERE a.entity_type='APPLICATION' AND a.action IN ('APPLICATION_CREATED','APPLICATION_REACTIVATED')
                ), events AS (
                    SELECT created_at AS ts,'application' AS kind FROM submissions
                    UNION ALL SELECT applied_at,'application' FROM pipeline p
                        WHERE NOT EXISTS (SELECT FROM submissions WHERE entity_id=p.application_id)
                    UNION ALL SELECT published_at,'drive' FROM campaigns WHERE published_at IS NOT NULL
                    UNION ALL SELECT offered_at,'offer' FROM pipeline WHERE offer_id IS NOT NULL
                    UNION ALL SELECT responded_at,decision FROM pipeline WHERE responded_at IS NOT NULL
                )
                SELECT to_char(ts AT TIME ZONE 'Asia/Kolkata','YYYY-MM') AS month,
                       count(*) FILTER (WHERE kind='application') AS applications,
                       count(*) FILTER (WHERE kind='drive') AS drives_published,
                       count(*) FILTER (WHERE kind='offer') AS offers_issued,
                       count(*) FILTER (WHERE kind='ACCEPTED') AS accepted,
                       count(*) FILTER (WHERE kind='DECLINED') AS declined
                FROM events GROUP BY 1 ORDER BY 1
                """,scope,Month.class);
    }

    private String studentPredicate(boolean placed) {
        return """
                WHERE (:term IS NULL OR strpos(lower(s.roll_no),lower(:term))>0 OR strpos(lower(s.full_name),lower(:term))>0)
                """ + (placed ? " AND b.student_id IS NOT NULL" : " AND b.student_id IS NULL");
    }

    private String studentRows(boolean placed, StudentSearch search) {
        var column = switch (search.sortBy()) {
            case "fullName" -> "full_name";
            case "branchCode" -> "branch_code";
            case "cgpa" -> "cgpa";
            case "batchYear" -> "batch_year";
            case "ctcLpa" -> "ctc_lpa";
            case "applications" -> "applications";
            case "offers" -> "offers";
            default -> "roll_no";
        };
        return BASE + """
                , totals AS (SELECT student_id,count(*) AS applications,count(offer_id) AS offers
                             FROM pipeline GROUP BY student_id)
                SELECT s.id AS student_id,s.roll_no,s.full_name,s.branch_code,s.batch_year,s.cgpa,
                       coalesce(t.applications,0) AS applications,coalesce(t.offers,0) AS offers,b.company_name,b.ctc_lpa
                FROM cohort s LEFT JOIN best b ON b.student_id=s.id LEFT JOIN totals t ON t.student_id=s.id
                """ + studentPredicate(placed)
                + " ORDER BY " + column + ("desc".equals(search.direction()) ? " DESC" : " ASC") + " NULLS LAST,s.id";
    }

    public PageResponse<StudentRow> students(Scope scope, StudentSearch search, boolean placed) {
        var sql = studentRows(placed,search);
        var args = params(scope).addValue("term",search.search(),Types.VARCHAR);
        var count = BASE + """
                SELECT count(*) FROM cohort s LEFT JOIN best b ON b.student_id=s.id
                """ + studentPredicate(placed);
        long total = db.queryForObject(count,args,Long.class);
        long offset = (long)search.page()*search.size();
        args.addValue("size",search.size()).addValue("offset",offset);
        var content = db.query(sql+" LIMIT :size OFFSET :offset",args,DataClassRowMapper.newInstance(StudentRow.class));
        return new PageResponse<>(content,search.page(),search.size(),total,
                (int)Math.ceilDiv(total,search.size()),offset+search.size()>=total);
    }

    public enum Export {
        PLACED(1), UNPLACED(2), BRANCHES(3), COMPANIES(4), PACKAGES(5), DRIVES(6);

        // Audit IDs are permanent even if this enum is reordered.
        public final long auditId;
        Export(long auditId) { this.auditId = auditId; }
    }

    public void export(Export report, Scope scope, StudentSearch search, Writer output) {
        var sql = switch (report) {
            case PLACED, UNPLACED -> studentRows(report==Export.PLACED,search);
            case BRANCHES -> BRANCHES;
            case COMPANIES -> COMPANIES;
            case PACKAGES -> BUCKETS;
            case DRIVES -> DRIVES;
        };
        var args = params(scope);
        if (search!=null) args.addValue("term",search.search(),Types.VARCHAR);
        db.query(sql,args,(ResultSetExtractor<Void>) rs -> {
            try {
                var csv = new CSVPrinter(output,CSVFormat.RFC4180);
                var meta = rs.getMetaData();
                for (int i=1;i<=meta.getColumnCount();i++) csv.print(meta.getColumnLabel(i));
                csv.println();
                while (rs.next()) {
                    for (int i=1;i<=meta.getColumnCount();i++) csv.print(safe(rs.getString(i)));
                    csv.println();
                }
                csv.flush();
                return null;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private String safe(String value) {
        if (value==null || value.isEmpty()) return value;
        String text = value.stripLeading();
        if ("\t\r\n".indexOf(value.charAt(0))>=0 || (!text.isEmpty() && "=+-@＝＋－＠".indexOf(text.charAt(0))>=0))
            return "'" + value;
        return value;
    }
}
