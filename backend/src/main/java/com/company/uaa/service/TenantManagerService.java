package com.company.uaa.service;

import com.company.uaa.dto.InviteTenantManagerRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.TenantManagerResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface TenantManagerService {
    public PagedResponse<TenantManagerResponse> listTenantManagers(
            UUID appId, UUID tenantId, Pageable pageable);

    public TenantManagerResponse assignOrInviteTenantManager(
            UUID appId, UUID tenantId, InviteTenantManagerRequest request);

    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId);
}
