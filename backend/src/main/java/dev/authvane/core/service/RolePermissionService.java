package dev.authvane.core.service;

import java.util.UUID;

public interface RolePermissionService {
    public void assignPermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);

    public void revokePermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId);
}
