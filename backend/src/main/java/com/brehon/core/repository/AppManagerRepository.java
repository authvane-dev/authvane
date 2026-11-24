package com.brehon.core.repository;

import com.brehon.core.model.AppManager;
import com.brehon.core.model.AppManagerStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppManagerRepository extends JpaRepository<AppManager, UUID> {

    Optional<AppManager> findByEmail(String email);

    boolean existsByEmail(String email);

    List<AppManager> findByStatusAndCreatedAtBefore(AppManagerStatus status, Instant threshold);
}
