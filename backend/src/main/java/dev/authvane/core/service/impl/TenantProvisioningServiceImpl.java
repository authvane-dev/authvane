package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.*;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.BuiltInRoles;
import dev.authvane.core.model.PermissionStatus;
import dev.authvane.core.model.TenantStatus;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.SlugValidatorService;
import dev.authvane.core.service.TenantProvisioningService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantProvisioningServiceImpl implements TenantProvisioningService {

    private final TenantRepository tenantRepository;
    private final AppRepository appRepository;
    private final RoleRepository roleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final RoleTemplateRepository roleTemplateRepository;
    private final RoleTemplatePermissionRepository roleTemplatePermissionRepository;
    private final SlugValidatorService slugValidator;
    private final AuditEventService auditEventService;

    @Transactional
    public Tenant createTenant(
            UUID appId, String slug, String name, Boolean selfRegistrationEnabled) {
        String trimmedSlug = slug != null ? slug.trim().toLowerCase() : "";
        String trimmedName = name != null ? name.trim() : "";

        slugValidator.validateTenantSlug(trimmedSlug);

        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        if (tenantRepository.existsByAppIdAndSlug(appId, trimmedSlug)) {
            throw new ApiException(
                    ErrorCode.SLUG_TAKEN,
                    "Tenant slug already taken for this application: " + trimmedSlug);
        }

        // 1. Create Tenant in ACTIVE status
        Tenant tenant =
                Tenant.builder()
                        .app(app)
                        .slug(trimmedSlug)
                        .name(trimmedName)
                        .status(TenantStatus.ACTIVE)
                        .selfRegistrationEnabled(
                                selfRegistrationEnabled != null ? selfRegistrationEnabled : true)
                        .build();

        Tenant savedTenant = tenantRepository.save(tenant);

        // 2. Create built-in TENANT_MANAGER role
        Role tenantManagerRole =
                Role.builder()
                        .app(app)
                        .tenant(savedTenant)
                        .name(BuiltInRoles.TENANT_MANAGER)
                        .description(
                                "Built-in Tenant Manager role with full tenant administrative privileges")
                        .builtIn(true)
                        .build();

        // 3. Query role templates for app
        List<RoleTemplate> templates = roleTemplateRepository.findByAppId(appId);

        List<Role> rolesToSave = new ArrayList<>();
        rolesToSave.add(tenantManagerRole);

        Map<UUID, Role> templateRoleMap = new HashMap<>();
        for (RoleTemplate template : templates) {
            Role role =
                    Role.builder()
                            .app(app)
                            .tenant(savedTenant)
                            .name(template.getName())
                            .description(template.getDescription())
                            .builtIn(false)
                            .build();
            rolesToSave.add(role);
            templateRoleMap.put(template.getId(), role);
        }

        // Batch save roles in a single operation
        List<Role> savedRoles = roleRepository.saveAll(rolesToSave);

        // 4. Copy template permissions for active permissions in fixed batch queries
        if (!templates.isEmpty()) {
            List<UUID> templateIds = templates.stream().map(RoleTemplate::getId).toList();
            List<RoleTemplatePermission> rtpList =
                    roleTemplatePermissionRepository.findByIdRoleTemplateIdIn(templateIds);

            List<RolePermission> rolePermissionsToSave = new ArrayList<>();
            for (RoleTemplatePermission rtp : rtpList) {
                Permission permission = rtp.getPermission();
                if (permission.getStatus() == PermissionStatus.ACTIVE) {
                    Role targetRole = templateRoleMap.get(rtp.getId().getRoleTemplateId());
                    if (targetRole != null) {
                        rolePermissionsToSave.add(new RolePermission(targetRole, permission, app));
                    }
                }
            }

            if (!rolePermissionsToSave.isEmpty()) {
                rolePermissionRepository.saveAll(rolePermissionsToSave);
            }
        }

        auditEventService.record(
                appId,
                savedTenant.getId(),
                AuditEventType.TENANT_CREATED,
                AuditTargetType.TENANT,
                savedTenant.getId(),
                Map.of("slug", savedTenant.getSlug(), "name", savedTenant.getName()));

        log.info(
                "Provisioned tenant id={}, slug={} for app={}",
                savedTenant.getId(),
                savedTenant.getSlug(),
                appId);
        return savedTenant;
    }
}
