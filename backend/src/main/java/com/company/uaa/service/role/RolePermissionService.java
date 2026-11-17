package com.company.uaa.service.role;

import java.util.UUID;

public interface RolePermissionService {
    public void assignPermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);

    public void revokePermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);
}
