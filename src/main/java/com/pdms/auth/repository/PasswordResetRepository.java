package com.pdms.auth.repository;

import com.pdms.auth.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.*;
import java.time.Instant;
import java.util.Optional;

public interface PasswordResetRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(byte[] hash);
    long countByUserIdAndCreatedAtAfter(Long userId, Instant since);

    @Modifying
    @Query("""
            update PasswordResetToken t set t.revokedAt=?2 where t.userId=?1
            and t.usedAt is null and t.revokedAt is null
            """)
    int revoke(Long userId, Instant now);

    @Modifying
    @Query("""
            update PasswordResetToken t set t.usedAt=?2 where t.id=?1 and t.usedAt is null
            and t.revokedAt is null and t.expiresAt > ?2
            """)
    int redeem(Long id, Instant now);
}
