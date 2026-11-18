package com.company.uaa.service.access;

import com.company.uaa.config.security.AppUserPrincipal;
import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);

    public void requireAppManager(UUID appId, UUID tenantId);

    public AppUserPrincipal requireTenantManagerOfApp(UUID appId);
}
