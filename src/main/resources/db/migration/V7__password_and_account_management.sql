ALTER TABLE users ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0 CHECK (token_version >= 0);

CREATE TABLE password_reset_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    token_hash BYTEA NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL CHECK (expires_at > created_at),
    used_at TIMESTAMPTZ CHECK (used_at >= created_at AND used_at < expires_at),
    revoked_at TIMESTAMPTZ CHECK (revoked_at >= created_at),
    CHECK (used_at IS NULL OR revoked_at IS NULL)
);
CREATE UNIQUE INDEX uq_reset_outstanding ON password_reset_tokens(user_id)
    WHERE used_at IS NULL AND revoked_at IS NULL;
CREATE INDEX idx_reset_recent ON password_reset_tokens(user_id, created_at);
