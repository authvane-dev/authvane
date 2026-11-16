package com.company.uaa.dto.permission;

import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PermissionResponse {
    private UUID id;
    private UUID appId;
    private String name;
    private String groupName;
    private String description;
    private List<EndpointDefinitionDto> endpoints;
    private PermissionSource source;
    private UUID registeredByClientId;
    private PermissionStatus status;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
