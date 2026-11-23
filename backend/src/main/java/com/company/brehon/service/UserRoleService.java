package com.company.brehon.service;

import java.util.UUID;

public interface UserRoleService {
    public void assignRole(UUID appId, UUID tenantId, UUID userId, UUID roleId);

    public void revokeRole(UUID appId, UUID tenantId, UUID userId, UUID roleId);
}
