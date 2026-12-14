package dev.authvane.core.service;

import dev.authvane.core.config.security.AppUserPrincipal;
import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);

    public void requireAppManager(UUID appId, UUID tenantId);

    public AppUserPrincipal requireTenantManagerOfApp(UUID appId);
}
