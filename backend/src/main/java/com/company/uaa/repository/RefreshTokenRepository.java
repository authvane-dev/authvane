package com.company.uaa.repository;

import com.company.uaa.model.entity.RefreshToken;
import com.company.uaa.model.enums.RevocationReason;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rt FROM RefreshToken rt WHERE rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.familyId = :familyId AND rt.revokedAt IS NULL
    """)
    int revokeByFamilyId(
            @Param("familyId") UUID familyId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.user.id = :userId AND rt.revokedAt IS NULL
    """)
    int revokeByUserId(
            @Param("userId") UUID userId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.appManager.id = :appManagerId AND rt.revokedAt IS NULL
    """)
    int revokeByAppManagerId(
            @Param("appManagerId") UUID appManagerId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.tenant.id = :tenantId AND rt.revokedAt IS NULL
    """)
    int revokeByTenantId(
            @Param("tenantId") UUID tenantId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.app.id = :appId AND rt.revokedAt IS NULL
    """)
    int revokeByAppId(
            @Param("appId") UUID appId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Modifying
    @Query(
            """
        UPDATE RefreshToken rt
        SET rt.revokedAt = :now, rt.revokedReason = :reason
        WHERE rt.client.id = :clientId AND rt.revokedAt IS NULL
    """)
    int revokeByClientId(
            @Param("clientId") UUID clientId,
            @Param("reason") RevocationReason reason,
            @Param("now") Instant now);

    @Query("SELECT MIN(rt.createdAt) FROM RefreshToken rt WHERE rt.familyId = :familyId")
    Optional<Instant> findSessionStartTime(@Param("familyId") UUID familyId);

    @Query("SELECT rt.id FROM RefreshToken rt WHERE rt.expiresAt < :threshold")
    List<UUID> findExpiredTokenIds(@Param("threshold") Instant threshold, Pageable pageable);

    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.id IN :ids")
    int deleteByIds(@Param("ids") List<UUID> ids);
}
