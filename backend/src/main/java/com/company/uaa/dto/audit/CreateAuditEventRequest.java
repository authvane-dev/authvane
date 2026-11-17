package com.company.uaa.dto.audit;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAuditEventRequest {
    private UUID appId;
    private UUID tenantId;

    @NotBlank private String actor;

    @NotBlank private String eventType;

    private String targetType;
    private UUID targetId;
    private Map<String, Object> details;
}
