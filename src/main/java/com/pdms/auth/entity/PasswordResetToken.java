package com.pdms.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "password_reset_tokens")
public class PasswordResetToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private byte[] tokenHash;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant usedAt;
    private Instant revokedAt;

    protected PasswordResetToken() {}

    public PasswordResetToken(Long userId, byte[] hash, Instant createdAt, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = hash.clone();
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public Long getUserId() { return userId; }
    public Long getId() { return id; }
}
