package com.brehon.core.service;

import com.brehon.core.model.AuditEvent;
import com.brehon.core.model.AuditEventType;
import java.util.Map;
import java.util.UUID;

public interface AuditEventService {
    public AuditEvent record(
            UUID appId,
            UUID tenantId,
            AuditEventType eventType,
            String targetType,
            UUID targetId,
            Map<String, Object> details);

    public AuditEvent recordInNewTransaction(
            UUID appId,
            UUID tenantId,
            AuditEventType eventType,
            String targetType,
            UUID targetId,
            Map<String, Object> details);
}
