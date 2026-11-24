package com.authvane.core.service;

import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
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
