package com.pdms.auth.repository;

import com.pdms.auth.entity.InvitationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface InvitationTokenRepository extends JpaRepository<InvitationToken, Long> {

    Optional<InvitationToken> findByTokenHash(byte[] tokenHash);

    // Only one concurrent redemption can update the row. Call inside the password transaction.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update InvitationToken t set t.usedAt = :now
            where t.id = :id and t.usedAt is null and t.revokedAt is null
              and t.expiresAt > :now
            """)
    int markUsedIfValid(@Param("id") Long id, @Param("now") Instant now);

    // Expired invitations still occupy the unique index until revoked.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update InvitationToken t set t.revokedAt = :now
            where t.user.id = :userId and t.usedAt is null and t.revokedAt is null
            """)
    int revokeOutstanding(@Param("userId") Long userId, @Param("now") Instant now);
}
