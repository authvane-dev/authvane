package com.company.uaa.service;

import com.company.uaa.model.AuditEvent;
import com.company.uaa.model.AuditEventType;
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
