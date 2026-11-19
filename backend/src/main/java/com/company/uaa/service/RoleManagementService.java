package com.company.uaa.service;

import com.company.uaa.dto.CreateRoleRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.RoleResponse;
import com.company.uaa.dto.UpdateRoleRequest;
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
