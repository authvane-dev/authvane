package com.company.uaa.service.tenant;

import com.company.uaa.dto.tenant.InviteTenantManagerRequest;
import com.company.uaa.dto.tenant.TenantManagerResponse;
import com.company.uaa.model.entity.Tenant;
import java.util.List;
import java.util.UUID;

public interface TenantManagerService {
    public List<TenantManagerResponse> listTenantManagers(UUID appId, UUID tenantId);
    public TenantManagerResponse assignOrInviteTenantManager( UUID appId, UUID tenantId, InviteTenantManagerRequest request);
    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId);
}
