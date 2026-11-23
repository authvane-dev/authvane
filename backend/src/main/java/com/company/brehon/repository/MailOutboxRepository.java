package com.company.brehon.repository;

import com.company.brehon.model.MailOutboxMessage;
import com.company.brehon.model.MailOutboxStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MailOutboxRepository extends JpaRepository<MailOutboxMessage, UUID> {

    @Query(
            value =
                    "SELECT * FROM mail_outbox WHERE status = 'PENDING' AND next_attempt_at <= :now"
                            + " ORDER BY next_attempt_at LIMIT :limit FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    List<MailOutboxMessage> lockDueBatch(@Param("now") Instant now, @Param("limit") int limit);

    @Modifying
    @Query("DELETE FROM MailOutboxMessage m WHERE m.status = :status AND m.createdAt < :threshold")
    int deleteByStatusCreatedBefore(
            @Param("status") MailOutboxStatus status, @Param("threshold") Instant threshold);

    long countByStatus(MailOutboxStatus status);
}
