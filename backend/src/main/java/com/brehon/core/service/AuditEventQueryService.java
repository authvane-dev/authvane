package com.brehon.core.service;

import com.brehon.core.dto.AuditEventResponse;
import com.brehon.core.dto.PagedResponse;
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
