package com.authvane.core.dto;

import com.authvane.core.model.EndpointDefinition;
import com.authvane.core.model.PermissionSource;
import com.authvane.core.model.PermissionStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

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
    private List<EndpointDefinition> endpoints;
    private PermissionSource source;
    private UUID registeredByClientId;
    private PermissionStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
