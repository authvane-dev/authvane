package com.brehon.core.service;

import com.brehon.core.model.Tenant;
import java.util.UUID;

public interface TenantProvisioningService {
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled);
}
