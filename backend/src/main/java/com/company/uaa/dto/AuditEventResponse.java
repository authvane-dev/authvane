package com.company.uaa.dto.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditEventResponse {
    private UUID id;
    private UUID appId;
    private UUID tenantId;
    private String actor;
    private String eventType;
    private String targetType;
    private UUID targetId;
    private Map<String, Object> details;
    private Instant createdAt;
}
