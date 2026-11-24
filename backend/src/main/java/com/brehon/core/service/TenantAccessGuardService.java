package com.brehon.core.service;

import com.brehon.core.config.security.AppUserPrincipal;
import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);

    public void requireAppManager(UUID appId, UUID tenantId);

    public AppUserPrincipal requireTenantManagerOfApp(UUID appId);
}
