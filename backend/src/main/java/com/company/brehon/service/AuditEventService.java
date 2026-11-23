package com.company.brehon.service;

import com.company.brehon.model.AuditEvent;
import com.company.brehon.model.AuditEventType;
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
