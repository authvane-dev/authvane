package com.company.brehon.service;

import com.company.brehon.model.Tenant;
import java.util.UUID;

public interface TenantProvisioningService {
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled);
}
