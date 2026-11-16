package com.company.uaa.dto.roletemplate;

import com.company.uaa.dto.permission.PermissionResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleTemplateResponse {
    private UUID id;
    private UUID appId;
    private String name;
    private String description;
    @Builder.Default
    private List<UUID> permissionIds = new ArrayList<>();
    @Builder.Default
    private Set<PermissionResponse> permissions = new HashSet<>();
    private int permissionCount;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
