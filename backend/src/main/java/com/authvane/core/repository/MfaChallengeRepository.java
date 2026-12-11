package com.authvane.core.repository;

import com.authvane.core.model.MfaChallenge;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MfaChallengeRepository extends JpaRepository<MfaChallenge, UUID> {

    Optional<MfaChallenge> findByTokenHash(String tokenHash);

    List<MfaChallenge> findByFederatedLoginAttemptIdAndConsumedAtIsNull(
            UUID federatedLoginAttemptId);

    @Modifying
    @Query(
            value =
                    "DELETE FROM mfa_challenges WHERE id IN ("
                            + "SELECT id FROM mfa_challenges "
                            + "WHERE expires_at < :cutoff "
                            + "OR (consumed_at IS NOT NULL AND consumed_at < :cutoff) "
                            + "LIMIT :batchSize)",
            nativeQuery = true)
    int deleteExpiredOrConsumedBatch(
            @Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}
