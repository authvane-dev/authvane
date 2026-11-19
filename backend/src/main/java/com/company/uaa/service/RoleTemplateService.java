package com.company.uaa.service;

import com.company.uaa.dto.CreateRoleTemplateRequest;
import com.company.uaa.dto.PagedResponse;
import com.company.uaa.dto.RoleTemplateResponse;
import com.company.uaa.dto.SetPermissionsRequest;
import com.company.uaa.dto.UpdateRoleTemplateRequest;
import com.company.uaa.model.BuiltInRoles;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface RoleTemplateService {
    public static final String RESERVED_ROLE_TENANT_MANAGER = BuiltInRoles.TENANT_MANAGER;

    public PagedResponse<RoleTemplateResponse> listRoleTemplates(
            UUID appId, UUID managerId, Pageable pageable);

    public RoleTemplateResponse getRoleTemplate(UUID appId, UUID managerId, UUID templateId);

    public RoleTemplateResponse createRoleTemplate(
            UUID appId, UUID managerId, CreateRoleTemplateRequest request);

    public RoleTemplateResponse updateRoleTemplate(
            UUID appId, UUID managerId, UUID templateId, UpdateRoleTemplateRequest request);

    public void deleteRoleTemplate(UUID appId, UUID managerId, UUID templateId);

    public RoleTemplateResponse setPermissions(
            UUID appId, UUID managerId, UUID templateId, SetPermissionsRequest request);
}
