package com.company.uaa.dto.audit;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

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
