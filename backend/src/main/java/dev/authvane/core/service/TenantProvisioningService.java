package dev.authvane.core.service;

import dev.authvane.core.model.Tenant;
import java.util.UUID;

public interface TenantProvisioningService {
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled);
}
