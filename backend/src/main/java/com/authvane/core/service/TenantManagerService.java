package com.authvane.core.service;

import com.authvane.core.dto.InviteTenantManagerRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.TenantManagerResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface TenantManagerService {
    public PagedResponse<TenantManagerResponse> listTenantManagers(
            UUID appId, UUID tenantId, Pageable pageable);

    public TenantManagerResponse assignOrInviteTenantManager(
            UUID appId, UUID tenantId, InviteTenantManagerRequest request);

    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId);
}
