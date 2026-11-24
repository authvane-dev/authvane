package com.brehon.core.service;

import com.brehon.core.dto.InviteTenantManagerRequest;
import com.brehon.core.dto.PagedResponse;
import com.brehon.core.dto.TenantManagerResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface TenantManagerService {
    public PagedResponse<TenantManagerResponse> listTenantManagers(
            UUID appId, UUID tenantId, Pageable pageable);

    public TenantManagerResponse assignOrInviteTenantManager(
            UUID appId, UUID tenantId, InviteTenantManagerRequest request);

    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId);
}
