-- ============================================================================
-- Placement Drive Management System
-- Flyway migration: V1__initial_schema.sql
-- Database: PostgreSQL
--
-- This migration creates the initial relational schema. Flyway owns schema
-- changes; Hibernate should use ddl-auto=validate, not create/update.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1. USERS
-- Shared login identity for students, TPO staff and company recruiters.
-- A password may be NULL until an invited user completes password setup.
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email               VARCHAR(255) NOT NULL,
    password_hash       VARCHAR(255),
    role                VARCHAR(30) NOT NULL,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    password_set_at     TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_users_email_not_blank
        CHECK (email = btrim(email) AND length(btrim(email)) > 0),
    CONSTRAINT chk_users_role
        CHECK (role IN ('STUDENT', 'TPO_ADMIN', 'TPO_VOLUNTEER', 'COMPANY_RECRUITER')),
    CONSTRAINT chk_users_password_state
        CHECK (
            (password_hash IS NULL AND password_set_at IS NULL)
            OR
            (password_hash IS NOT NULL AND password_set_at IS NOT NULL)
        )
);

-- Email uniqueness is case-insensitive: Alice@example.com and
-- alice@example.com are treated as the same address.
CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));
CREATE INDEX idx_users_role ON users (role);

-- ---------------------------------------------------------------------------
-- 2. BRANCHES
-- Controlled list of academic branches offered by the college.
-- ---------------------------------------------------------------------------
CREATE TABLE branches (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code        VARCHAR(20) NOT NULL UNIQUE,
    name        VARCHAR(120) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_branches_code_upper
        CHECK (code = UPPER(code)),
    CONSTRAINT chk_branches_code_not_blank
        CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_branches_name_not_blank
        CHECK (length(btrim(name)) > 0)
);

-- ---------------------------------------------------------------------------
-- 3. STUDENTS
-- Academic profile associated with one shared user account.
-- ---------------------------------------------------------------------------
CREATE TABLE students (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id             BIGINT NOT NULL UNIQUE,
    roll_no             VARCHAR(40) NOT NULL UNIQUE,
    full_name           VARCHAR(150) NOT NULL,
    branch_id           BIGINT NOT NULL,
    batch_year          SMALLINT NOT NULL,
    cgpa                NUMERIC(4,2) NOT NULL,
    backlogs            INTEGER NOT NULL DEFAULT 0,
    is_verified         BOOLEAN NOT NULL DEFAULT FALSE,
    verified_by_user_id BIGINT,
    verified_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_students_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_students_branch
        FOREIGN KEY (branch_id) REFERENCES branches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_students_verified_by
        FOREIGN KEY (verified_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_students_roll_no_not_blank
        CHECK (length(btrim(roll_no)) > 0),
    CONSTRAINT chk_students_full_name_not_blank
        CHECK (length(btrim(full_name)) > 0),
    CONSTRAINT chk_students_batch_year
        CHECK (batch_year BETWEEN 2000 AND 2200),
    CONSTRAINT chk_students_cgpa
        CHECK (cgpa BETWEEN 0 AND 10),
    CONSTRAINT chk_students_backlogs
        CHECK (backlogs >= 0),
    CONSTRAINT chk_students_verification_state
        CHECK (
            (is_verified = FALSE AND verified_by_user_id IS NULL AND verified_at IS NULL)
            OR
            (is_verified = TRUE AND verified_by_user_id IS NOT NULL AND verified_at IS NOT NULL)
        )
);

CREATE INDEX idx_students_branch_batch ON students (branch_id, batch_year);

-- ---------------------------------------------------------------------------
-- 4. COMPANIES
-- ---------------------------------------------------------------------------
CREATE TABLE companies (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(180) NOT NULL UNIQUE,
    website     VARCHAR(500),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_companies_name_not_blank
        CHECK (length(btrim(name)) > 0)
);

-- ---------------------------------------------------------------------------
-- 5. RECRUITER PROFILES
-- A recruiter belongs to exactly one company. The composite unique key is
-- referenced below to ensure recruiter-drive assignments share a company.
-- ---------------------------------------------------------------------------
CREATE TABLE recruiter_profiles (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT NOT NULL UNIQUE,
    company_id  BIGINT NOT NULL,
    designation VARCHAR(120),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_recruiter_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_recruiter_profiles_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_recruiter_profiles_id_company
        UNIQUE (id, company_id)
);

CREATE INDEX idx_recruiter_profiles_company ON recruiter_profiles (company_id);

-- ---------------------------------------------------------------------------
-- 6. DRIVES
-- ctc_lpa is one package figure in this version. Package ranges can be added
-- later if the college's placement policy requires them.
-- ---------------------------------------------------------------------------
CREATE TABLE drives (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id              BIGINT NOT NULL,
    job_role                VARCHAR(180) NOT NULL,
    drive_type              VARCHAR(30) NOT NULL,
    ctc_lpa                 NUMERIC(10,2),
    batch_year              SMALLINT NOT NULL,
    min_cgpa                NUMERIC(4,2) NOT NULL DEFAULT 0,
    max_backlogs            INTEGER NOT NULL DEFAULT 0,
    apply_2n_minus_1_rule   BOOLEAN NOT NULL,
    deadline                TIMESTAMPTZ NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_by_user_id      BIGINT NOT NULL,
    updated_by_user_id      BIGINT,
    published_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_drives_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_drives_created_by
        FOREIGN KEY (created_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_drives_updated_by
        FOREIGN KEY (updated_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_drives_type
        CHECK (drive_type IN ('INTERNSHIP', 'FULL_TIME', 'INTERN_PLUS_FTE')),
    CONSTRAINT chk_drives_status
        CHECK (status IN ('DRAFT', 'OPEN', 'CLOSED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_drives_ctc
        CHECK (
            (drive_type = 'INTERNSHIP' AND ctc_lpa IS NULL)
            OR
            (drive_type IN ('FULL_TIME', 'INTERN_PLUS_FTE') AND ctc_lpa IS NOT NULL AND ctc_lpa > 0)
        ),
    CONSTRAINT chk_drives_batch_year
        CHECK (batch_year BETWEEN 2000 AND 2200),
    CONSTRAINT chk_drives_min_cgpa
        CHECK (min_cgpa BETWEEN 0 AND 10),
    CONSTRAINT chk_drives_max_backlogs
        CHECK (max_backlogs >= 0),
    CONSTRAINT chk_drives_job_role_not_blank
        CHECK (length(btrim(job_role)) > 0),
    CONSTRAINT chk_drives_published_at
        CHECK (
            (status = 'DRAFT' AND published_at IS NULL)
            OR status = 'CANCELLED'
            OR (status IN ('OPEN', 'CLOSED', 'COMPLETED') AND published_at IS NOT NULL)
        ),
    CONSTRAINT uq_drives_id_company
        UNIQUE (id, company_id)
);

CREATE INDEX idx_drives_company ON drives (company_id);
CREATE INDEX idx_drives_open_deadline ON drives (deadline) WHERE status = 'OPEN';

-- ---------------------------------------------------------------------------
-- 7. DRIVE_BRANCHES
-- Many-to-many bridge: a drive can be open to multiple branches.
-- ---------------------------------------------------------------------------
CREATE TABLE drive_branches (
    drive_id   BIGINT NOT NULL,
    branch_id  BIGINT NOT NULL,

    CONSTRAINT pk_drive_branches PRIMARY KEY (drive_id, branch_id),
    CONSTRAINT fk_drive_branches_drive
        FOREIGN KEY (drive_id) REFERENCES drives (id) ON DELETE CASCADE,
    CONSTRAINT fk_drive_branches_branch
        FOREIGN KEY (branch_id) REFERENCES branches (id) ON DELETE RESTRICT
);

CREATE INDEX idx_drive_branches_branch ON drive_branches (branch_id);

-- ---------------------------------------------------------------------------
-- 8. DRIVE_RECRUITERS
-- Explicit recruiter-to-drive assignment. Composite foreign keys guarantee
-- that the recruiter and drive belong to the same company.
-- ---------------------------------------------------------------------------
CREATE TABLE drive_recruiters (
    drive_id      BIGINT NOT NULL,
    recruiter_id  BIGINT NOT NULL,
    company_id    BIGINT NOT NULL,
    assigned_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_drive_recruiters PRIMARY KEY (drive_id, recruiter_id),
    CONSTRAINT fk_drive_recruiters_drive_company
        FOREIGN KEY (drive_id, company_id)
        REFERENCES drives (id, company_id) ON DELETE CASCADE,
    CONSTRAINT fk_drive_recruiters_recruiter_company
        FOREIGN KEY (recruiter_id, company_id)
        REFERENCES recruiter_profiles (id, company_id) ON DELETE CASCADE
);

CREATE INDEX idx_drive_recruiters_recruiter ON drive_recruiters (recruiter_id);

-- ---------------------------------------------------------------------------
-- 9. APPLICATIONS
-- One row per student per drive. A withdrawn application can be reactivated
-- by updating the existing row before the deadline; do not insert a duplicate.
-- ---------------------------------------------------------------------------
CREATE TABLE applications (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    student_id   BIGINT NOT NULL,
    drive_id     BIGINT NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'APPLIED',
    applied_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    withdrawn_at TIMESTAMPTZ,

    CONSTRAINT fk_applications_student
        FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_applications_drive
        FOREIGN KEY (drive_id) REFERENCES drives (id) ON DELETE RESTRICT,
    CONSTRAINT uq_applications_student_drive
        UNIQUE (student_id, drive_id),
    CONSTRAINT chk_applications_status
        CHECK (status IN ('APPLIED', 'SHORTLISTED', 'SELECTED', 'REJECTED', 'WITHDRAWN')),
    CONSTRAINT chk_applications_withdrawn_at
        CHECK (
            (status = 'WITHDRAWN' AND withdrawn_at IS NOT NULL)
            OR
            (status <> 'WITHDRAWN' AND withdrawn_at IS NULL)
        ),
    CONSTRAINT uq_applications_id_drive
        UNIQUE (id, drive_id)
);

CREATE INDEX idx_applications_drive_status ON applications (drive_id, status);
CREATE INDEX idx_applications_student ON applications (student_id);

-- ---------------------------------------------------------------------------
-- 10. ROUNDS
-- Recruitment rounds are configured by TPO and ordered within a drive.
-- ---------------------------------------------------------------------------
CREATE TABLE rounds (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    drive_id    BIGINT NOT NULL,
    name        VARCHAR(120) NOT NULL,
    seq_no      INTEGER NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_rounds_drive
        FOREIGN KEY (drive_id) REFERENCES drives (id) ON DELETE CASCADE,
    CONSTRAINT uq_rounds_drive_seq
        UNIQUE (drive_id, seq_no),
    CONSTRAINT chk_rounds_seq_no
        CHECK (seq_no > 0),
    CONSTRAINT chk_rounds_name_not_blank
        CHECK (length(btrim(name)) > 0),
    CONSTRAINT uq_rounds_id_drive
        UNIQUE (id, drive_id)
);

-- The unique constraint above already creates an index beginning with drive_id.

-- ---------------------------------------------------------------------------
-- 11. ROUND_RESULTS
-- Composite foreign keys ensure the application and round belong to the same
-- drive. One result per application per round.
-- ---------------------------------------------------------------------------
CREATE TABLE round_results (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id      BIGINT NOT NULL,
    round_id            BIGINT NOT NULL,
    drive_id            BIGINT NOT NULL,
    result              VARCHAR(20) NOT NULL,
    updated_by_user_id  BIGINT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_round_results_application_drive
        FOREIGN KEY (application_id, drive_id)
        REFERENCES applications (id, drive_id) ON DELETE CASCADE,
    CONSTRAINT fk_round_results_round_drive
        FOREIGN KEY (round_id, drive_id)
        REFERENCES rounds (id, drive_id) ON DELETE CASCADE,
    CONSTRAINT fk_round_results_updated_by
        FOREIGN KEY (updated_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_round_results_application_round
        UNIQUE (application_id, round_id),
    CONSTRAINT chk_round_results_result
        CHECK (result IN ('PASSED', 'FAILED', 'ABSENT'))
);

CREATE INDEX idx_round_results_application ON round_results (application_id);

-- ---------------------------------------------------------------------------
-- 12. OFFERS
-- At most one official offer per application. A student can still receive
-- offers from multiple different applications/drives.
-- ---------------------------------------------------------------------------
CREATE TABLE offers (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id      BIGINT NOT NULL UNIQUE,
    offer_type          VARCHAR(30) NOT NULL,
    ctc_lpa             NUMERIC(10,2),
    status              VARCHAR(20) NOT NULL DEFAULT 'OFFERED',
    offered_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by_user_id  BIGINT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_offers_application
        FOREIGN KEY (application_id) REFERENCES applications (id) ON DELETE RESTRICT,
    CONSTRAINT fk_offers_created_by
        FOREIGN KEY (created_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_offers_type
        CHECK (offer_type IN ('INTERNSHIP', 'FULL_TIME', 'INTERN_PLUS_FTE')),
    CONSTRAINT chk_offers_status
        CHECK (status IN ('OFFERED', 'ACCEPTED', 'DECLINED')),
    CONSTRAINT chk_offers_ctc
        CHECK (
            (offer_type = 'INTERNSHIP' AND ctc_lpa IS NULL)
            OR
            (offer_type IN ('FULL_TIME', 'INTERN_PLUS_FTE') AND ctc_lpa IS NOT NULL AND ctc_lpa > 0)
        )
);

-- ---------------------------------------------------------------------------
-- 13. NOTIFICATIONS
-- Database-backed outbox. Application changes and PENDING notification rows
-- should be committed in the same transaction. A worker sends them later.
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id           BIGINT NOT NULL,
    drive_id          BIGINT,
    notification_type VARCHAR(60) NOT NULL,
    subject           VARCHAR(255) NOT NULL,
    body              TEXT NOT NULL,
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts          INTEGER NOT NULL DEFAULT 0,
    idempotency_key   VARCHAR(180) NOT NULL UNIQUE,
    available_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_at         TIMESTAMPTZ,
    sent_at           TIMESTAMPTZ,
    last_error        TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_drive
        FOREIGN KEY (drive_id) REFERENCES drives (id) ON DELETE SET NULL,
    CONSTRAINT chk_notifications_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED')),
    CONSTRAINT chk_notifications_attempts
        CHECK (attempts >= 0),
    CONSTRAINT chk_notifications_sent_at
        CHECK (
            (status = 'SENT' AND sent_at IS NOT NULL)
            OR
            (status <> 'SENT' AND sent_at IS NULL)
        ),
    CONSTRAINT chk_notifications_required_text
        CHECK (
            length(btrim(notification_type)) > 0
            AND length(btrim(subject)) > 0
            AND length(btrim(idempotency_key)) > 0
        )
);

CREATE INDEX idx_notifications_pending_available
    ON notifications (available_at, id)
    WHERE status = 'PENDING';
CREATE INDEX idx_notifications_processing_locked
    ON notifications (locked_at)
    WHERE status = 'PROCESSING';

-- ---------------------------------------------------------------------------
-- 14. AUDIT_LOGS
-- entity_type + entity_id is intentionally polymorphic, so entity_id cannot
-- have a normal foreign key to every possible business table.
-- ---------------------------------------------------------------------------
CREATE TABLE audit_logs (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT,
    action      VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id   BIGINT NOT NULL,
    details     JSONB NOT NULL DEFAULT '{}'::JSONB,
    reason      TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_audit_logs_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_audit_logs_action_not_blank
        CHECK (length(btrim(action)) > 0),
    CONSTRAINT chk_audit_logs_entity_type_not_blank
        CHECK (length(btrim(entity_type)) > 0)
);

CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at DESC);

-- ---------------------------------------------------------------------------
-- AUTOMATIC updated_at MAINTENANCE
-- Defaults set timestamps on INSERT. This trigger refreshes updated_at on
-- UPDATE for tables that have an updated_at column.
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_students_updated_at
    BEFORE UPDATE ON students
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_companies_updated_at
    BEFORE UPDATE ON companies
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_drives_updated_at
    BEFORE UPDATE ON drives
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_applications_updated_at
    BEFORE UPDATE ON applications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_rounds_updated_at
    BEFORE UPDATE ON rounds
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_round_results_updated_at
    BEFORE UPDATE ON round_results
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_offers_updated_at
    BEFORE UPDATE ON offers
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON notifications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- End of V1.
