package dev.authvane.core.repository;

import dev.authvane.core.model.MailThrottleEvent;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MailThrottleEventRepository extends JpaRepository<MailThrottleEvent, UUID> {

    long countByThrottleKeyAndCreatedAtAfter(String throttleKey, Instant since);

    @Modifying
    @Query("DELETE FROM MailThrottleEvent e WHERE e.createdAt < :threshold")
    int deleteCreatedBefore(@Param("threshold") Instant threshold);
}
