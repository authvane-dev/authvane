package dev.authvane.core.service;

import dev.authvane.core.dto.CreateRoleRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.RoleResponse;
import dev.authvane.core.dto.UpdateRoleRequest;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface RoleManagementService {
    public PagedResponse<RoleResponse> listRoles(UUID appId, UUID tenantId, Pageable pageable);

    public RoleResponse getRole(UUID appId, UUID tenantId, UUID roleId);

    public RoleResponse createRole(UUID appId, UUID tenantId, CreateRoleRequest request);

    public RoleResponse updateRole(
            UUID appId, UUID tenantId, UUID roleId, UpdateRoleRequest request);

    public void deleteRole(UUID appId, UUID tenantId, UUID roleId);
}
