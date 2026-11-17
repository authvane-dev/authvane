package com.company.uaa.mapper;

import com.company.uaa.dto.audit.AuditEventResponse;
import com.company.uaa.dto.audit.CreateAuditEventRequest;
import com.company.uaa.model.entity.AuditEvent;
import java.util.HashMap;
import org.springframework.stereotype.Service;

@Service
public class AuditEventMapper implements BaseMapper<AuditEvent, AuditEventResponse> {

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
        event.setDetails(
                request.getDetails() != null
                        ? new HashMap<>(request.getDetails())
                        : new HashMap<>());
        return event;
    }

    @Override
    public AuditEvent toEntity(AuditEventResponse response) {
        if (response == null) {
            return null;
        }
        AuditEvent event = new AuditEvent();
        event.setId(response.getId());
        event.setAppId(response.getAppId());
        event.setTenantId(response.getTenantId());
        event.setActor(response.getActor());
        event.setEventType(response.getEventType());
        event.setTargetType(response.getTargetType());
        event.setTargetId(response.getTargetId());
        event.setDetails(
                response.getDetails() != null
                        ? new HashMap<>(response.getDetails())
                        : new HashMap<>());
        event.setCreatedAt(response.getCreatedAt());
        return event;
    }

    @Override
    public AuditEventResponse toDTO(AuditEvent event) {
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

    @Override
    public AuditEventResponse toResponse(AuditEvent event) {
        return toDTO(event);
    }
}
