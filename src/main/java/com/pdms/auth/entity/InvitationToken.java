package com.pdms.auth.entity;

import com.pdms.user.entity.User;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "invitation_tokens")
public class InvitationToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "token_hash", nullable = false, unique = true, updatable = false)
    private byte[] tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected InvitationToken() {
        // Required by JPA
    }

    public static InvitationToken create(User user, byte[] tokenHash, Instant createdAt, Instant expiresAt) {
        Objects.requireNonNull(tokenHash, "tokenHash");
        if (tokenHash.length != 32) {
            throw new IllegalArgumentException("Invitation digest must be 32 bytes");
        }

        InvitationToken token = new InvitationToken();
        token.user = Objects.requireNonNull(user, "user");
        token.tokenHash = tokenHash.clone();
        token.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        token.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        return token;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
