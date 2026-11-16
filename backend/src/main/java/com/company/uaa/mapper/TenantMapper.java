package com.company.uaa.mapper;

import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.TenantResponse;
import com.company.uaa.dto.tenant.UpdateTenantRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.enums.TenantStatus;
import org.springframework.stereotype.Component;

@Component
public class TenantMapper {

    public Tenant toEntity(CreateTenantRequest request, App app) {
        if (request == null) {
            return null;
        }
        Tenant tenant = new Tenant();
        tenant.setApp(app);
        tenant.setSlug(request.getSlug());
        tenant.setName(request.getName());
        tenant.setStatus(TenantStatus.ACTIVE);
        tenant.setSelfRegistrationEnabled(request.getSelfRegistrationEnabled() == null || request.getSelfRegistrationEnabled());
        return tenant;
    }

    public TenantResponse toResponse(Tenant tenant) {
        if (tenant == null) {
            return null;
        }
        return TenantResponse.builder()
                .id(tenant.getId())
                .appId(tenant.getApp() != null ? tenant.getApp().getId() : null)
                .slug(tenant.getSlug())
                .name(tenant.getName())
                .status(tenant.getStatus())
                .selfRegistrationEnabled(tenant.isSelfRegistrationEnabled())
                .defaultRoleId(tenant.getDefaultRole() != null ? tenant.getDefaultRole().getId() : null)
                .defaultRoleName(tenant.getDefaultRole() != null ? tenant.getDefaultRole().getName() : null)
                .createdAt(tenant.getCreatedAt())
                .updatedAt(tenant.getUpdatedAt())
                .createdBy(tenant.getCreatedBy())
                .updatedBy(tenant.getUpdatedBy())
                .build();
    }

    public void updateEntity(Tenant tenant, UpdateTenantRequest request, Role defaultRole) {
        if (tenant == null || request == null) {
            return;
        }
        if (request.getName() != null) {
            tenant.setName(request.getName());
        }
        if (request.getStatus() != null) {
            tenant.setStatus(request.getStatus());
        }
        if (request.getSelfRegistrationEnabled() != null) {
            tenant.setSelfRegistrationEnabled(request.getSelfRegistrationEnabled());
        }
        if (request.getDefaultRoleId() != null) {
            tenant.setDefaultRole(defaultRole);
        }
    }
}
