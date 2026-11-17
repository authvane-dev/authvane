package com.company.uaa.service.tenant;

import java.util.List;
import java.util.UUID;

import com.company.uaa.dto.common.PagedResponse;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.TenantResponse;
import com.company.uaa.dto.tenant.TenantSummaryResponse;
import com.company.uaa.dto.tenant.UpdateTenantRequest;
import com.company.uaa.dto.tenant.UpdateTenantSettingsRequest;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TenantManagementService {
    public PagedResponse<TenantSummaryResponse> listTenants(UUID appId, UUID managerId, String query, Pageable pageable);
    public TenantResponse getTenant(UUID appId, UUID managerId, UUID tenantId);
    public TenantResponse getTenant(UUID appId, UUID tenantId);
    public TenantResponse createTenant(UUID appId, UUID managerId, CreateTenantRequest request);
    public TenantResponse updateTenant(UUID appId, UUID managerId, UUID tenantId, UpdateTenantRequest request);
    public TenantResponse updateTenantSettings(UUID appId, UUID tenantId, UpdateTenantSettingsRequest request);
    public void disableTenant(UUID appId, UUID managerId, UUID tenantId);
    public void enableTenant(UUID appId, UUID managerId, UUID tenantId);
    public void deleteTenant(UUID appId, UUID managerId, UUID tenantId);
    public List<RoleResponse> listRoles(UUID appId, UUID managerId, UUID tenantId);
}
