package com.company.brehon.dto;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleResponse {
    private UUID id;
    private UUID appId;
    private UUID tenantId;
    private String name;
    private String description;
    private boolean builtIn;
    private Set<PermissionResponse> permissions;
    private Long permissionCount;
    private Long userCount;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
