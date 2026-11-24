package com.authvane.core.service;

import com.authvane.core.dto.AuditEventResponse;
import com.authvane.core.dto.PagedResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AuditEventQueryService {
    public PagedResponse<AuditEventResponse> queryAuditEvents(
            UUID appId,
            UUID managerId,
            UUID tenantId,
            String eventType,
            String actor,
            Instant from,
            Instant to,
            Pageable pageable);
}
