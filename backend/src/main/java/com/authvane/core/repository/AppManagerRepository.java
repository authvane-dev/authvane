package com.authvane.core.repository;

import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AppManagerRepository extends JpaRepository<AppManager, UUID> {

    Optional<AppManager> findByEmail(String email);

    boolean existsByEmail(String email);

    List<AppManager> findByStatusAndCreatedAtBefore(AppManagerStatus status, Instant threshold);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM AppManager m WHERE m.id = :id")
    Optional<AppManager> findByIdForUpdate(@Param("id") UUID id);
}
