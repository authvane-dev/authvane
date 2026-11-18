package com.company.uaa.service.tenant;

import com.company.uaa.model.entity.Tenant;
import java.util.UUID;

public interface TenantProvisioningService {
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled);
}
