package com.company.brehon.service;

import com.company.brehon.config.security.AppUserPrincipal;
import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);

    public void requireAppManager(UUID appId, UUID tenantId);

    public AppUserPrincipal requireTenantManagerOfApp(UUID appId);
}
