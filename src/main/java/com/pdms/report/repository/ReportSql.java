package com.pdms.report.repository;

// Each application has at most one offer. Never join individual round rows into this base.
final class ReportSql {
    private ReportSql() {}

    static final String BASE = """
            WITH cohort AS (
                SELECT s.id, s.roll_no, s.full_name, s.is_verified, s.cgpa, s.batch_year, s.branch_id,
                       b.code AS branch_code, b.name AS branch_name
                FROM students s JOIN branches b ON b.id=s.branch_id
                WHERE s.batch_year=coalesce(:year,s.batch_year) AND b.code=coalesce(:branch,b.code)
            ), campaigns AS (
                SELECT d.*, c.name AS company_name FROM drives d JOIN companies c ON c.id=d.company_id
                WHERE d.batch_year=coalesce(:year,d.batch_year)
                  AND (CAST(:branch AS text) IS NULL OR EXISTS (
                     SELECT 1 FROM drive_branches db JOIN branches b ON b.id=db.branch_id
                     WHERE db.drive_id=d.id AND b.code=:branch))
            ), pipeline AS (
                SELECT a.id AS application_id, a.student_id, a.drive_id, a.status, a.applied_at, o.id AS offer_id,
                       o.ctc_lpa, o.monthly_stipend, o.offered_at, o.responded_at, c0.name AS company_name,
                       CASE WHEN o.status='OFFERED' AND o.response_deadline<=transaction_timestamp()
                            THEN 'EXPIRED' ELSE o.status END AS decision
                FROM applications a JOIN cohort s ON s.id=a.student_id JOIN drives d ON d.id=a.drive_id
                JOIN companies c0 ON c0.id=d.company_id
                LEFT JOIN offers o ON o.application_id=a.id
            ), best AS (
                SELECT DISTINCT ON (student_id) student_id, ctc_lpa, company_name
                FROM pipeline WHERE decision='ACCEPTED' AND ctc_lpa IS NOT NULL
                ORDER BY student_id,ctc_lpa DESC,offer_id
            )
            """;

    static final String PROGRESSION = BASE + """
            , stages AS (
                SELECT rc.application_id, bool_or(r.status='COMPLETED' AND rr.result='PASSED'
                       AND EXISTS (SELECT 1 FROM rounds later WHERE later.drive_id=r.drive_id
                                   AND later.seq_no>r.seq_no)) AS shortlisted
                FROM pipeline p JOIN round_candidates rc ON rc.application_id=p.application_id
                JOIN rounds r ON r.id=rc.round_id
                LEFT JOIN round_results rr ON rr.round_id=rc.round_id AND rr.application_id=rc.application_id
                GROUP BY rc.application_id
            ), outcomes AS (
                SELECT p.*, t.application_id IS NOT NULL AS participated, coalesce(t.shortlisted,false) AS shortlisted
                FROM pipeline p LEFT JOIN stages t USING(application_id)
            )
            """;

    static final String COHORT_METRICS = """
            count(*) AS students, count(b.student_id) AS placed, count(*)-count(b.student_id) AS unplaced,
            round(100.0*count(b.student_id)/count(*),2) AS placement_percentage,
            round(avg(b.ctc_lpa),2) AS average_ctc_lpa
            FROM cohort s LEFT JOIN best b ON s.id=b.student_id
            """;

    static final String BRANCHES = BASE + "SELECT branch_code,branch_name," + COHORT_METRICS
            + " GROUP BY branch_code,branch_name ORDER BY branch_code";
    static final String TRENDS = BASE + "SELECT batch_year," + COHORT_METRICS
            + " GROUP BY batch_year ORDER BY batch_year";

    static final String RATES = """
            coalesce(round(100.0*count(*) FILTER (WHERE p.status='SELECTED')/nullif(count(p.application_id),0),2),0) AS selection_rate,
            coalesce(round(100.0*count(*) FILTER (WHERE p.decision='ACCEPTED')/nullif(count(p.offer_id),0),2),0) AS acceptance_rate
            """;
    static final String COMPANIES = BASE + """
            SELECT d.company_id,d.company_name,count(DISTINCT d.id) AS drives,count(p.application_id) AS applications,
                   count(*) FILTER (WHERE p.status='SELECTED') AS selected, count(p.offer_id) AS offers,
                   count(*) FILTER (WHERE p.decision='ACCEPTED') AS accepted,
                   count(DISTINCT p.student_id) FILTER (WHERE p.decision='ACCEPTED') AS unique_students_recruited,
                   max(p.ctc_lpa) AS highest_offered_ctc_lpa,
            """ + RATES + """
            FROM campaigns d LEFT JOIN pipeline p ON d.id=p.drive_id
            GROUP BY d.company_id,d.company_name ORDER BY accepted DESC,d.company_id
            """;
    static final String DRIVES = PROGRESSION + """
            SELECT d.id AS drive_id,d.company_name,d.job_role,d.status,count(p.application_id) AS applications,
                   count(*) FILTER (WHERE p.participated) AS participated,
                   count(*) FILTER (WHERE p.shortlisted) AS shortlisted,
                   count(*) FILTER (WHERE p.status='SELECTED') AS selected, count(p.offer_id) AS offers,
                   count(*) FILTER (WHERE p.decision='ACCEPTED') AS accepted,
            """ + RATES + """
            FROM campaigns d LEFT JOIN outcomes p ON p.drive_id=d.id
            GROUP BY d.id,d.company_name,d.job_role,d.status ORDER BY d.id DESC
            """;

    static final String BUCKETS = BASE + """
            SELECT label AS range_lpa, count(b.student_id) AS students
            FROM (VALUES (0,3,'[0,3)'),(3,5,'[3,5)'),(5,10,'[5,10)'),(10,15,'[10,15)'),
                         (15,20,'[15,20)'),(20,NULL,'[20,+inf)')) AS bins(lo,hi,label)
            LEFT JOIN best b ON b.ctc_lpa>=lo AND (hi IS NULL OR b.ctc_lpa<hi)
            GROUP BY lo,label ORDER BY lo
            """;
}
