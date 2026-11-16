package com.company.uaa.mapper;

import com.company.uaa.dto.audit.AuditEventResponse;
import com.company.uaa.dto.audit.CreateAuditEventRequest;
import com.company.uaa.model.entity.AuditEvent;
import org.springframework.stereotype.Component;

import java.util.HashMap;

@Component
public class AuditEventMapper {

    public AuditEvent toEntity(CreateAuditEventRequest request) {
        if (request == null) {
            return null;
        }
        AuditEvent event = new AuditEvent();
        event.setAppId(request.getAppId());
        event.setTenantId(request.getTenantId());
        event.setActor(request.getActor());
        event.setEventType(request.getEventType());
        event.setTargetType(request.getTargetType());
        event.setTargetId(request.getTargetId());
        event.setDetails(request.getDetails() != null ? new HashMap<>(request.getDetails()) : new HashMap<>());
        return event;
    }

    public AuditEventResponse toResponse(AuditEvent event) {
        if (event == null) {
            return null;
        }
        return AuditEventResponse.builder()
                .id(event.getId())
                .appId(event.getAppId())
                .tenantId(event.getTenantId())
                .actor(event.getActor())
                .eventType(event.getEventType())
                .targetType(event.getTargetType())
                .targetId(event.getTargetId())
                .details(event.getDetails())
                .createdAt(event.getCreatedAt())
                .build();
    }
}
