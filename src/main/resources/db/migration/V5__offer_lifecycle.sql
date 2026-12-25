ALTER TABLE offers
    DROP CONSTRAINT chk_offers_status,
    ADD COLUMN response_deadline TIMESTAMPTZ NOT NULL,
    ADD COLUMN responded_at TIMESTAMPTZ,
    ADD COLUMN expired_at TIMESTAMPTZ,
    ADD COLUMN joining_date DATE,
    ADD COLUMN monthly_stipend NUMERIC(10,2),
    ADD COLUMN remarks VARCHAR(2000),
    ADD COLUMN decline_reason VARCHAR(1000),
    ADD CONSTRAINT chk_offer_deadline CHECK (response_deadline > offered_at),
    ADD CONSTRAINT chk_offer_stipend CHECK (
        monthly_stipend IS NULL OR (offer_type <> 'FULL_TIME' AND monthly_stipend > 0)
    ),
    ADD CONSTRAINT chk_offer_reason CHECK (decline_reason IS NULL OR status='DECLINED'),
    ADD CONSTRAINT chk_offer_lifecycle CHECK (
        (status='OFFERED' AND responded_at IS NULL AND expired_at IS NULL)
        OR (status IN ('ACCEPTED','DECLINED') AND expired_at IS NULL AND responded_at IS NOT NULL
            AND responded_at >= offered_at AND responded_at < response_deadline)
        OR (status='EXPIRED' AND responded_at IS NULL AND expired_at IS NOT NULL AND expired_at >= response_deadline)
    );

CREATE INDEX idx_offers_due ON offers(response_deadline, id) WHERE status='OFFERED';
CREATE INDEX idx_offers_status_time ON offers(status, offered_at DESC);
