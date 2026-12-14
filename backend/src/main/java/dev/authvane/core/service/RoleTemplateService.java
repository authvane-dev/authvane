package dev.authvane.core.service;

import dev.authvane.core.dto.CreateRoleTemplateRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.RoleTemplateResponse;
import dev.authvane.core.dto.SetPermissionsRequest;
import dev.authvane.core.dto.UpdateRoleTemplateRequest;
import dev.authvane.core.model.BuiltInRoles;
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
