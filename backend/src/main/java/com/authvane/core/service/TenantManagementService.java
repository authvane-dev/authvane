package com.authvane.core.service;

import com.authvane.core.dto.CreateTenantRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.RoleResponse;
import com.authvane.core.dto.TenantResponse;
import com.authvane.core.dto.TenantSummaryResponse;
import com.authvane.core.dto.UpdateTenantRequest;
import com.authvane.core.dto.UpdateTenantSettingsRequest;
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
