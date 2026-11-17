package com.company.uaa.service.access;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Tenant;
import java.util.UUID;

public interface TenantAccessGuardService {
    public TenantAccessLevel require(UUID appId, UUID tenantId);
    public void requireAppManager(UUID appId, UUID tenantId);
}
