package com.company.uaa.repository;

import com.company.uaa.model.entity.AuditEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditEventRepository
        extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

    List<AuditEvent> findByAppIdOrderByCreatedAtDesc(UUID appId);

    List<AuditEvent> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
