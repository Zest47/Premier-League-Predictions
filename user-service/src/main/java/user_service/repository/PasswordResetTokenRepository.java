
package user_service.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import user_service.entity.PasswordResetToken;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepository
        extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(
            String tokenHash
    );

    long countByUserIdAndCreatedAtAfter(
            Long userId,
            OffsetDateTime createdAt
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT t FROM PasswordResetToken t
        WHERE t.tokenHash = :tokenHash
        """)
    Optional<PasswordResetToken> findByTokenHashForUpdate(
            @Param("tokenHash") String tokenHash
    );

    @Modifying
    @Query("""
        UPDATE PasswordResetToken t
        SET t.revokedAt = :now
        WHERE t.userId = :userId
          AND t.usedAt IS NULL
          AND t.revokedAt IS NULL
        """)
    int revokeAllForUser(
            @Param("userId") Long userId,
            @Param("now") OffsetDateTime now
    );

    @Modifying
    @Query("""
        DELETE FROM PasswordResetToken t
        WHERE t.expiresAt < :cutoff
        """)
        int deleteExpiredBefore(
                @Param("cutoff") OffsetDateTime cutoff
        );

    @Query("""
        SELECT t.userId FROM PasswordResetToken t
        WHERE t.tokenHash = :tokenHash
        """)
    Optional<Long> findUserIdByTokenHash(
            @Param("tokenHash") String tokenHash
    );
}
