package com.company.uaa.dto.role;

import com.company.uaa.dto.permission.PermissionResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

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
