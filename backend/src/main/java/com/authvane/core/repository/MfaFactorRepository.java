package com.authvane.core.repository;

import com.authvane.core.model.MfaFactor;
import com.authvane.core.model.MfaFactorStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MfaFactorRepository extends JpaRepository<MfaFactor, UUID> {

    Optional<MfaFactor> findByAppManagerIdAndStatus(UUID appManagerId, MfaFactorStatus status);

    Optional<MfaFactor> findByUserIdAndStatus(UUID userId, MfaFactorStatus status);

    boolean existsByAppManagerIdAndStatus(UUID appManagerId, MfaFactorStatus status);

    boolean existsByUserIdAndStatus(UUID userId, MfaFactorStatus status);

    @Query("SELECT f.user.id FROM MfaFactor f WHERE f.user.id IN :userIds AND f.status = :status")
    List<UUID> findUserIdsWithStatus(
            @Param("userIds") Collection<UUID> userIds, @Param("status") MfaFactorStatus status);

    void deleteByAppManagerIdAndStatus(UUID appManagerId, MfaFactorStatus status);

    void deleteByUserIdAndStatus(UUID userId, MfaFactorStatus status);

    void deleteByAppManagerId(UUID appManagerId);

    void deleteByUserId(UUID userId);

    @Modifying
    @Query(
            value =
                    "DELETE FROM mfa_factors WHERE id IN ("
                            + "SELECT id FROM mfa_factors "
                            + "WHERE status = 'PENDING' AND created_at < :cutoff "
                            + "LIMIT :batchSize)",
            nativeQuery = true)
    int deleteExpiredPendingBatch(
            @Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
