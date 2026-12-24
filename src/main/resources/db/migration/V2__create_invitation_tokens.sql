CREATE TABLE invitation_tokens (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    token_hash  BYTEA NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,

    -- Store the 32-byte SHA-256 digest, never the invitation link or raw token.
    CONSTRAINT chk_invitation_hash_length CHECK (octet_length(token_hash) = 32),
    CONSTRAINT chk_invitation_expiry CHECK (expires_at > created_at),
    CONSTRAINT chk_invitation_usage CHECK (
        used_at IS NULL OR (used_at >= created_at AND used_at < expires_at)
    ),
    CONSTRAINT chk_invitation_revocation CHECK (
        revoked_at IS NULL OR revoked_at >= created_at
    ),
    CONSTRAINT chk_invitation_terminal_state CHECK (used_at IS NULL OR revoked_at IS NULL)
);

-- Revoke the previous outstanding invitation before reissuing, even if expired.
CREATE UNIQUE INDEX uq_invitation_outstanding_user ON invitation_tokens (user_id)
    WHERE used_at IS NULL AND revoked_at IS NULL;
