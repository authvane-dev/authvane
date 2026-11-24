package com.brehon.core.dto;

import com.brehon.core.model.EndpointDefinition;
import com.brehon.core.model.PermissionSource;
import com.brehon.core.model.PermissionStatus;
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
