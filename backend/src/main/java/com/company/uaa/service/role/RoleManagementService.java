package com.company.uaa.service.role;

import com.company.uaa.dto.role.CreateRoleRequest;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.role.UpdateRoleRequest;
import com.company.uaa.model.entity.Role;
import java.util.List;
import java.util.UUID;

public interface RoleManagementService {
    public List<RoleResponse> listRoles(UUID appId, UUID tenantId);
    public RoleResponse getRole(UUID appId, UUID tenantId, UUID roleId);
    public RoleResponse createRole(UUID appId, UUID tenantId, CreateRoleRequest request);
    public RoleResponse updateRole(UUID appId, UUID tenantId, UUID roleId, UpdateRoleRequest request);
    public void deleteRole(UUID appId, UUID tenantId, UUID roleId);
}
