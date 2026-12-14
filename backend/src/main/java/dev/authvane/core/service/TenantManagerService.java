package dev.authvane.core.service;

import dev.authvane.core.dto.InviteTenantManagerRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.TenantManagerResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface TenantManagerService {
    public PagedResponse<TenantManagerResponse> listTenantManagers(
            UUID appId, UUID tenantId, Pageable pageable);

    public TenantManagerResponse assignOrInviteTenantManager(
            UUID appId, UUID tenantId, InviteTenantManagerRequest request);

    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId);
}
