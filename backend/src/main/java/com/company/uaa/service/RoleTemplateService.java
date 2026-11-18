package com.company.uaa.service.roletemplate;

import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.RoleTemplateResponse;
import com.company.uaa.dto.roletemplate.SetPermissionsRequest;
import com.company.uaa.dto.roletemplate.UpdateRoleTemplateRequest;
import com.company.uaa.model.BuiltInRoles;
import java.util.List;
import java.util.UUID;

public interface RoleTemplateService {
    public static final String RESERVED_ROLE_TENANT_MANAGER = BuiltInRoles.TENANT_MANAGER;

    public List<RoleTemplateResponse> listRoleTemplates(UUID appId, UUID managerId);

    public RoleTemplateResponse getRoleTemplate(UUID appId, UUID managerId, UUID templateId);

    public RoleTemplateResponse createRoleTemplate(
            UUID appId, UUID managerId, CreateRoleTemplateRequest request);

    public RoleTemplateResponse updateRoleTemplate(
            UUID appId, UUID managerId, UUID templateId, UpdateRoleTemplateRequest request);

    public void deleteRoleTemplate(UUID appId, UUID managerId, UUID templateId);

    public RoleTemplateResponse setPermissions(
            UUID appId, UUID managerId, UUID templateId, SetPermissionsRequest request);
}
