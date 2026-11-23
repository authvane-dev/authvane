package com.company.brehon.service.impl;

import com.company.brehon.model.AuditEvent;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.service.ActorContextService;
import com.company.brehon.service.AfterCommit;
import com.company.brehon.service.AuditEventService;
import io.micrometer.core.instrument.MeterRegistry;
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
    private final MeterRegistry meterRegistry;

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

        AuditEvent saved = auditEventRepository.save(event);
        String scope = appId == null ? "platform" : "app";
        AfterCommit.run(
                () ->
                        meterRegistry
                                .counter(
                                        "brehon.audit.events",
                                        "type",
                                        eventType.name(),
                                        "scope",
                                        scope)
                                .increment());
        return saved;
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
