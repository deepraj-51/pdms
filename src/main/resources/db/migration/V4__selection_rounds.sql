ALTER TABLE rounds
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    ADD COLUMN scheduled_at TIMESTAMPTZ,
    ADD COLUMN venue VARCHAR(500),
    ADD COLUMN instructions VARCHAR(2000),
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN completed_at TIMESTAMPTZ,
    ADD COLUMN published_by_user_id BIGINT REFERENCES users(id),
    ADD CONSTRAINT chk_round_lifecycle CHECK (
        (status='SCHEDULED' AND started_at IS NULL AND completed_at IS NULL AND published_by_user_id IS NULL)
        OR (status='IN_PROGRESS' AND started_at IS NOT NULL AND completed_at IS NULL AND published_by_user_id IS NULL)
        OR (status='COMPLETED' AND started_at IS NOT NULL AND completed_at IS NOT NULL
            AND completed_at >= started_at AND published_by_user_id IS NOT NULL)
    );

CREATE UNIQUE INDEX uq_round_in_progress ON rounds(drive_id) WHERE status='IN_PROGRESS';

-- Keep the original attendance list even after application statuses change.
CREATE TABLE round_candidates (
    round_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    drive_id BIGINT NOT NULL,
    PRIMARY KEY (round_id, application_id),
    FOREIGN KEY (round_id, drive_id) REFERENCES rounds(id, drive_id) ON DELETE CASCADE,
    FOREIGN KEY (application_id, drive_id) REFERENCES applications(id, drive_id) ON DELETE CASCADE
);

INSERT INTO round_candidates(round_id, application_id, drive_id)
SELECT round_id, application_id, drive_id FROM round_results;

ALTER TABLE round_results ADD CONSTRAINT fk_result_candidate
    FOREIGN KEY (round_id, application_id) REFERENCES round_candidates(round_id, application_id);
CREATE INDEX idx_round_candidates_application ON round_candidates(application_id);
