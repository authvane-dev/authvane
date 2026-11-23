package com.company.brehon.repository;

import com.company.brehon.model.AuditEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditEventRepository
        extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

    List<AuditEvent> findByAppIdOrderByCreatedAtDesc(UUID appId);

    List<AuditEvent> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    @Query("SELECT e.id FROM AuditEvent e WHERE e.createdAt < :threshold")
    List<UUID> findIdsCreatedBefore(@Param("threshold") Instant threshold, Pageable pageable);

    @Modifying
    @Query("DELETE FROM AuditEvent e WHERE e.id IN :ids")
    int deleteByIds(@Param("ids") List<UUID> ids);
}
