package com.brehon.core.service;

import com.brehon.core.dto.CreateTenantRequest;
import com.brehon.core.dto.PagedResponse;
import com.brehon.core.dto.RoleResponse;
import com.brehon.core.dto.TenantResponse;
import com.brehon.core.dto.TenantSummaryResponse;
import com.brehon.core.dto.UpdateTenantRequest;
import com.brehon.core.dto.UpdateTenantSettingsRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface TenantManagementService {
    public PagedResponse<TenantSummaryResponse> listTenants(
            UUID appId, UUID managerId, String query, Pageable pageable);

    public TenantResponse getTenant(UUID appId, UUID managerId, UUID tenantId);

    public TenantResponse getTenant(UUID appId, UUID tenantId);

    public TenantResponse createTenant(UUID appId, UUID managerId, CreateTenantRequest request);

    public TenantResponse updateTenant(
            UUID appId, UUID managerId, UUID tenantId, UpdateTenantRequest request);

    public TenantResponse updateTenantSettings(
            UUID appId, UUID tenantId, UpdateTenantSettingsRequest request);

    public void disableTenant(UUID appId, UUID managerId, UUID tenantId);

    public void enableTenant(UUID appId, UUID managerId, UUID tenantId);

    public void deleteTenant(UUID appId, UUID managerId, UUID tenantId);

    public List<RoleResponse> listRoles(UUID appId, UUID managerId, UUID tenantId);
}
