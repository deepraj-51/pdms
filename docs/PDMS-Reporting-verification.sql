-- Read-only checks for PDMS-Reporting.postman_collection.json.
-- Run as-is for all students, or replace the two NULL values in filters
-- with the reportYear and quoted reportBranch captured in Postman.
WITH filters AS (
    SELECT NULL::integer AS batch_year, NULL::text AS branch_code
), cohort AS (
    SELECT s.id, s.batch_year, b.code, s.is_verified
    FROM students s JOIN branches b ON b.id=s.branch_id CROSS JOIN filters f
    WHERE (f.batch_year IS NULL OR s.batch_year=f.batch_year)
      AND (f.branch_code IS NULL OR b.code=f.branch_code)
), per_student AS (
    SELECT s.id, s.batch_year, s.code, s.is_verified,
           max(o.ctc_lpa) FILTER (WHERE o.status='ACCEPTED'
               AND o.offer_type IN ('FULL_TIME','INTERN_PLUS_FTE')) AS package,
           count(a.id) AS applications, count(o.id) AS offers,
           count(*) FILTER (WHERE o.status='ACCEPTED') AS accepted,
           count(*) FILTER (WHERE o.status='OFFERED' AND o.response_deadline>statement_timestamp()) AS pending,
           count(*) FILTER (WHERE o.status='EXPIRED' OR
               (o.status='OFFERED' AND o.response_deadline<=statement_timestamp())) AS expired
    FROM cohort s LEFT JOIN applications a ON a.student_id=s.id
    LEFT JOIN offers o ON o.application_id=a.id
    GROUP BY s.id,s.batch_year,s.code,s.is_verified
)
SELECT batch_year, code, count(*) AS total, count(*) FILTER (WHERE is_verified) AS verified,
       count(package) AS placed, count(*)-count(package) AS unplaced,
       coalesce(round(100.0*count(package)/nullif(count(*),0),2),0) AS placement_percentage,
       max(package) AS highest, round(avg(package),2) AS average,
       percentile_cont(0.5) WITHIN GROUP (ORDER BY package) AS median,
       coalesce(sum(applications),0) AS applications, coalesce(sum(offers),0) AS offers,
       coalesce(sum(accepted),0) AS accepted, coalesce(sum(pending),0) AS pending, coalesce(sum(expired),0) AS expired
FROM per_student GROUP BY GROUPING SETS ((batch_year,code),()) ORDER BY batch_year,code;

-- Company and drive reports count accepted internship offers alongside salary offers.
SELECT d.id, d.batch_year, d.job_role, count(a.id) AS applications,
       count(*) FILTER (WHERE a.status='SELECTED') AS selected,
       count(o.id) AS offers, count(*) FILTER (WHERE o.status='ACCEPTED') AS accepted
FROM drives d LEFT JOIN applications a ON a.drive_id=d.id LEFT JOIN offers o ON o.application_id=a.id
GROUP BY d.id ORDER BY d.id DESC;

-- One entry per successful CSV export. The six fixed report IDs identify report types.
SELECT id, created_at, user_id, entity_id, details->>'report' AS report, details->'filters' AS filters
FROM audit_logs WHERE action='REPORT_EXPORTED' AND entity_type='REPORT'
ORDER BY id DESC LIMIT 6;
