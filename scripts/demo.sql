-- Run only through seed-demo.ps1. Never truncate or update an existing dataset.
BEGIN;
DO $$
BEGIN
    IF current_database() <> 'pdms_demo' OR current_user <> 'pdms_demo' THEN
        RAISE EXCEPTION 'Requires the isolated demo database';
    END IF;
END $$;
LOCK TABLE users IN EXCLUSIVE MODE;
SELECT EXISTS (SELECT FROM audit_logs WHERE action='DEMO_SEEDED') AS seeded \gset
\if :seeded
    \echo Demo already seeded. No changes.
    ROLLBACK;
    \quit
\endif
DO $$
BEGIN
    IF EXISTS (SELECT FROM users) OR EXISTS (SELECT FROM branches) OR EXISTS (SELECT FROM companies) THEN
        RAISE EXCEPTION 'Expected an empty migrated demo database';
    END IF;
END $$;

CREATE EXTENSION IF NOT EXISTS pgcrypto;
\getenv secret DEMO_PASSWORD
INSERT INTO users(email,role,password_hash,password_set_at,created_at)
SELECT email,role,crypt(:'secret',gen_salt('bf',10)),now()-interval '31 days',now()-interval '32 days'
FROM (
    SELECT 'admin@example.invalid' AS email,'TPO_ADMIN' AS role
    UNION ALL SELECT 'student'||n||'@example.invalid','STUDENT' FROM generate_series(1,40) n
    UNION ALL SELECT 'recruiter'||n||'@example.invalid','COMPANY_RECRUITER' FROM generate_series(1,5) n
) accounts;
\unset secret
SELECT id AS admin FROM users WHERE role='TPO_ADMIN' \gset
INSERT INTO users(email,role) VALUES ('pending@example.invalid','STUDENT');

INSERT INTO branches(code,name) VALUES ('CSE','Computer Science'),('IT','Information Technology'),
('ECE','Electronics'),('ME','Mechanical'),('EE','Electrical');
INSERT INTO students(user_id,roll_no,full_name,branch_id,batch_year,cgpa,backlogs,is_verified,verified_by_user_id,verified_at,created_at)
SELECT u.id,'DM'||(100+n),'Demo Student '||n,b.id,CASE WHEN n<=35 THEN 2027 ELSE 2028 END,
       7+(n%11)*0.25,CASE WHEN n>35 THEN 1 ELSE 0 END,n<=35,
       CASE WHEN n<=35 THEN :admin END,CASE WHEN n<=35 THEN now()-interval '30 days' END,now()-interval '31 days'
FROM generate_series(1,40) n
JOIN users u ON u.email='student'||n||'@example.invalid'
JOIN branches b ON b.code=(ARRAY['CSE','IT','ECE','ME','EE'])[(n-1)%5+1];

INSERT INTO companies(name) SELECT 'Demo Company '||n FROM generate_series(1,8) n;
INSERT INTO recruiter_profiles(user_id,company_id,designation)
SELECT u.id,c.id,'Campus Recruiter' FROM generate_series(1,5) n
JOIN users u ON u.email='recruiter'||n||'@example.invalid' JOIN companies c ON c.name='Demo Company '||n;

INSERT INTO drives(company_id,job_role,drive_type,ctc_lpa,batch_year,min_cgpa,max_backlogs,
                   apply_2n_minus_1_rule,deadline,status,created_by_user_id,published_at,created_at)
SELECT c.id,'Graduate Engineer '||n,'FULL_TIME',6+n,2027,7,0,n=11,
       now()+CASE WHEN n<=7 THEN interval '-14 days' ELSE interval '14 days' END,
       CASE WHEN n<=5 THEN 'COMPLETED' WHEN n<=7 THEN 'CLOSED' WHEN n<=11 THEN 'OPEN'
            WHEN n=12 THEN 'DRAFT' ELSE 'CANCELLED' END,
       :admin,CASE WHEN n<>12 THEN now()-interval '25 days' END,now()-interval '26 days'
FROM generate_series(1,13) n JOIN companies c ON c.name='Demo Company '||((n-1)%8+1);
INSERT INTO drive_branches(drive_id,branch_id) SELECT d.id,b.id FROM drives d CROSS JOIN branches b;
INSERT INTO drive_recruiters(drive_id,recruiter_id,company_id)
SELECT d.id,r.id,d.company_id FROM drives d JOIN recruiter_profiles r USING(company_id);

-- Each finished drive selects three distinct students. The next two are mid-process.
CREATE TEMP TABLE cohort ON COMMIT DROP AS
SELECT d.id drive_id,s.id student_id,n,k FROM generate_series(1,10) n CROSS JOIN generate_series(1,8) k
JOIN students s ON true JOIN drives d ON true
WHERE d.job_role='Graduate Engineer '||n AND s.roll_no='DM'||(101+((n-1)*3+k-1)%35);
INSERT INTO applications(drive_id,student_id,status,applied_at,withdrawn_at)
SELECT drive_id,student_id,CASE WHEN k=8 THEN 'WITHDRAWN' WHEN n<=5 AND k<=3 THEN 'SELECTED'
       WHEN n<=5 THEN 'REJECTED' WHEN n<=7 THEN 'SHORTLISTED' ELSE 'APPLIED' END,
       now()-interval '20 days',CASE WHEN k=8 THEN now()-interval '19 days' END FROM cohort;

INSERT INTO rounds(drive_id,name,seq_no,status,scheduled_at,started_at,completed_at,published_by_user_id,created_at)
SELECT d.id,CASE WHEN seq=1 THEN 'Assessment' ELSE 'Interview' END,seq,
       CASE WHEN d.status='COMPLETED' THEN 'COMPLETED' WHEN d.job_role='Graduate Engineer 6' THEN 'IN_PROGRESS' ELSE 'SCHEDULED' END,
       CASE WHEN d.status='COMPLETED' THEN now()-(13-seq)*interval '1 day' ELSE now() END,
       CASE WHEN d.status='COMPLETED' THEN now()-(13-seq)*interval '1 day' WHEN d.job_role='Graduate Engineer 6' THEN now() END,
       CASE WHEN d.status='COMPLETED' THEN now()-(13-seq)*interval '1 day'+interval '2 hours' END,
       CASE WHEN d.status='COMPLETED' THEN :admin END,now()-interval '13 days'
FROM drives d CROSS JOIN generate_series(1,2) seq WHERE d.status='COMPLETED' OR (d.status='CLOSED' AND seq=1);
INSERT INTO round_candidates(round_id,application_id,drive_id)
SELECT r.id,a.id,a.drive_id FROM applications a JOIN rounds r ON r.drive_id=a.drive_id
JOIN cohort c ON c.student_id=a.student_id AND c.drive_id=a.drive_id
WHERE r.status<>'SCHEDULED' AND c.k<=CASE WHEN r.seq_no=1 THEN 7 ELSE 5 END;
INSERT INTO round_results(application_id,round_id,drive_id,result,updated_by_user_id,created_at)
SELECT rc.application_id,r.id,r.drive_id,CASE WHEN c.k<=7-2*r.seq_no THEN 'PASSED' ELSE 'FAILED' END,:admin,r.completed_at
FROM round_candidates rc JOIN rounds r ON r.id=rc.round_id JOIN applications a ON a.id=rc.application_id
JOIN cohort c ON c.student_id=a.student_id AND c.drive_id=a.drive_id WHERE r.status='COMPLETED';

INSERT INTO offers(application_id,offer_type,ctc_lpa,status,offered_at,created_by_user_id,response_deadline,
                   responded_at,expired_at,created_at)
SELECT a.id,d.drive_type,d.ctc_lpa,CASE WHEN k=1 THEN 'ACCEPTED' WHEN k=2 THEN 'DECLINED'
       WHEN n<=2 THEN 'EXPIRED' ELSE 'OFFERED' END,now()-interval '8 days',:admin,
       CASE WHEN k=3 AND n<=2 THEN now()-interval '1 day' ELSE now()+interval '7 days' END,
       CASE WHEN k<=2 THEN now()-interval '5 days' END,CASE WHEN k=3 AND n<=2 THEN now()-interval '1 day' END,
       now()-interval '8 days'
FROM applications a JOIN drives d ON d.id=a.drive_id JOIN cohort c USING(student_id,drive_id)
WHERE a.status='SELECTED';
INSERT INTO audit_logs(user_id,action,entity_type,entity_id) VALUES (:admin,'DEMO_SEEDED','USER',:admin);
COMMIT;
