package dev.authvane.core.service;

import dev.authvane.core.dto.CreateTenantRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.RoleResponse;
import dev.authvane.core.dto.TenantResponse;
import dev.authvane.core.dto.TenantSummaryResponse;
import dev.authvane.core.dto.UpdateTenantRequest;
import dev.authvane.core.dto.UpdateTenantSettingsRequest;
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
