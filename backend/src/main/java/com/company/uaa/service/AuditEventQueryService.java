package com.company.uaa.service.audit;

import com.company.uaa.dto.audit.AuditEventResponse;
import com.company.uaa.dto.common.PagedResponse;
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
