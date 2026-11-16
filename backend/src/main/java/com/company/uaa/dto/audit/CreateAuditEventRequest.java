package com.company.uaa.dto.audit;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAuditEventRequest {
    private UUID appId;
    private UUID tenantId;

    @NotBlank
    private String actor;

    @NotBlank
    private String eventType;

    private String targetType;
    private UUID targetId;
    private Map<String, Object> details;
}
