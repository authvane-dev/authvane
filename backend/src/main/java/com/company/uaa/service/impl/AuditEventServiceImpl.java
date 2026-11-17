package com.company.uaa.service.impl;

import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.service.ActorContextService;
import com.company.uaa.service.AuditEventService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditEventServiceImpl implements AuditEventService {

    private final AuditEventRepository auditEventRepository;
    private final ActorContextService actorContext;

    @Transactional
    public AuditEvent record(
            UUID appId,
            UUID tenantId,
            AuditEventType eventType,
            String targetType,
            UUID targetId,
            Map<String, Object> details) {

        String actor = actorContext.getCurrentActor();
        AuditEvent event =
                AuditEvent.builder()
                        .appId(appId)
                        .tenantId(tenantId)
                        .actor(actor)
                        .eventType(eventType.name())
                        .targetType(targetType)
                        .targetId(targetId)
                        .details(details != null ? details : Map.of())
                        .build();

        return auditEventRepository.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEvent recordInNewTransaction(
            UUID appId,
            UUID tenantId,
            AuditEventType eventType,
            String targetType,
            UUID targetId,
            Map<String, Object> details) {

        return record(appId, tenantId, eventType, targetType, targetId, details);
    }
}
