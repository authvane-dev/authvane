package com.company.uaa.repository;

import com.company.uaa.model.entity.VerificationToken;
import com.company.uaa.model.enums.VerificationTokenType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

    Optional<VerificationToken> findByTokenHash(String tokenHash);

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT vt FROM VerificationToken vt WHERE vt.tokenHash = :tokenHash")
    Optional<VerificationToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<VerificationToken> findByTokenHashAndTokenType(
            String tokenHash, VerificationTokenType tokenType);

    @Modifying
    @Query(
            """
        UPDATE VerificationToken vt
        SET vt.usedAt = :now
        WHERE vt.user.id = :userId AND vt.usedAt IS NULL
    """)
    int invalidateAllUnusedByUserId(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE VerificationToken vt
        SET vt.usedAt = :now
        WHERE vt.user.id = :userId AND vt.tokenType = :tokenType AND vt.usedAt IS NULL
    """)
    int invalidateUnusedByUserIdAndType(
            @Param("userId") UUID userId,
            @Param("tokenType") VerificationTokenType tokenType,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE VerificationToken vt
        SET vt.usedAt = :now
        WHERE vt.appManager.id = :appManagerId AND vt.tokenType = :tokenType AND vt.usedAt IS NULL
    """)
    int invalidateUnusedByAppManagerIdAndType(
            @Param("appManagerId") UUID appManagerId,
            @Param("tokenType") VerificationTokenType tokenType,
            @Param("now") Instant now);

    List<VerificationToken> findByAppManagerId(UUID appManagerId);

    @Query("SELECT vt.id FROM VerificationToken vt WHERE vt.expiresAt < :threshold")
    List<UUID> findExpiredTokenIds(@Param("threshold") Instant threshold, Pageable pageable);

    @Modifying
    @Query("DELETE FROM VerificationToken vt WHERE vt.id IN :ids")
    int deleteByIds(@Param("ids") List<UUID> ids);
}
