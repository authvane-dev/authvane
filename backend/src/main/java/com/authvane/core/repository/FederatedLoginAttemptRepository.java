package com.authvane.core.repository;

import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FederatedLoginAttemptRepository
        extends JpaRepository<FederatedLoginAttempt, UUID> {

    Optional<FederatedLoginAttempt> findByStateHash(String stateHash);

    @Query(
            """
        SELECT a FROM FederatedLoginAttempt a
        JOIN FETCH a.app
        JOIN FETCH a.identityProvider
        JOIN FETCH a.client
        WHERE a.stateHash = :stateHash
    """)
    Optional<FederatedLoginAttempt> findWithDetailsByStateHash(
            @Param("stateHash") String stateHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM FederatedLoginAttempt a WHERE a.exchangeCodeHash = :exchangeCodeHash")
    Optional<FederatedLoginAttempt> findByExchangeCodeHashForUpdate(
            @Param("exchangeCodeHash") String exchangeCodeHash);

    @Modifying
    @Query(
            """
        UPDATE FederatedLoginAttempt a
        SET a.status = :nextStatus
        WHERE a.id = :id
          AND a.status = :expectedStatus
          AND a.expiresAt > :now
    """)
    int transitionStatusIfExpectedAndNotExpired(
            @Param("id") UUID id,
            @Param("expectedStatus") FederatedLoginAttemptStatus expectedStatus,
            @Param("nextStatus") FederatedLoginAttemptStatus nextStatus,
            @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM FederatedLoginAttempt a WHERE a.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
