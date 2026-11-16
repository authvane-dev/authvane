package com.company.uaa.dto.roletemplate;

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
public class RoleTemplateResponse {
    private UUID id;
    private UUID appId;
    private String name;
    private String description;
    private Set<PermissionResponse> permissions;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
