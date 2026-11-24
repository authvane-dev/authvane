package com.authvane.core.service;

import com.authvane.core.model.Tenant;
import java.util.UUID;

public interface TenantProvisioningService {
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled);
}
