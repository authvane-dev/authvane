package com.company.uaa.service.access;

import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);

    public void requireAppManager(UUID appId, UUID tenantId);
}
