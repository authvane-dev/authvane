package com.company.uaa.service.role;

import com.company.uaa.model.entity.Permission;
import java.util.UUID;

public interface RolePermissionService {
    public void assignPermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);
    public void revokePermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);
}
