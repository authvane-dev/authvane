package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.CreateRoleTemplateRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.RoleTemplateResponse;
import com.company.brehon.dto.SetPermissionsRequest;
import com.company.brehon.dto.UpdateRoleTemplateRequest;
import com.company.brehon.model.App;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.BuiltInRoles;
import com.company.brehon.model.Permission;
import com.company.brehon.model.PermissionStatus;
import com.company.brehon.model.RoleTemplate;
import com.company.brehon.model.RoleTemplatePermission;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.PermissionRepository;
import com.company.brehon.repository.RoleTemplatePermissionRepository;
import com.company.brehon.repository.RoleTemplateRepository;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.RoleTemplateService;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoleTemplateServiceImpl implements RoleTemplateService {

    public static final String RESERVED_ROLE_TENANT_MANAGER = BuiltInRoles.TENANT_MANAGER;

    private final RoleTemplateRepository roleTemplateRepository;
    private final RoleTemplatePermissionRepository roleTemplatePermissionRepository;
    private final PermissionRepository permissionRepository;
    private final AppRepository appRepository;
    private final AppAccessGuardService appAccessGuard;
    private final AuditEventService auditEventService;

    @Transactional(readOnly = true)
    public PagedResponse<RoleTemplateResponse> listRoleTemplates(
            UUID appId, UUID managerId, Pageable pageable) {
        appAccessGuard.requireMember(appId, managerId);

        // Query 1: Find role templates page for this app
        Page<RoleTemplate> page = roleTemplateRepository.findByAppId(appId, pageable);
        if (page.isEmpty()) {
            return PagedResponse.of(page, Collections.emptyList());
        }

        // Query 2: Find all role template permissions for all template IDs in page in a single
        // query
        List<UUID> templateIds = page.getContent().stream().map(RoleTemplate::getId).toList();
        List<RoleTemplatePermission> rtpList =
                roleTemplatePermissionRepository.findByIdRoleTemplateIdIn(templateIds);

        Map<UUID, List<UUID>> permissionsByTemplate =
                rtpList.stream()
                        .collect(
                                Collectors.groupingBy(
                                        rtp -> rtp.getId().getRoleTemplateId(),
                                        Collectors.mapping(
                                                rtp -> rtp.getId().getPermissionId(),
                                                Collectors.toList())));

        List<RoleTemplateResponse> content =
                page.getContent().stream()
                        .map(
                                t -> {
                                    List<UUID> perms =
                                            permissionsByTemplate.getOrDefault(
                                                    t.getId(), Collections.emptyList());
                                    return RoleTemplateResponse.builder()
                                            .id(t.getId())
                                            .appId(appId)
                                            .name(t.getName())
                                            .description(t.getDescription())
                                            .permissionIds(perms)
                                            .permissionCount(perms.size())
                                            .createdAt(t.getCreatedAt())
                                            .updatedAt(t.getUpdatedAt())
                                            .build();
                                })
                        .toList();

        return PagedResponse.of(page, content);
    }

    @Transactional(readOnly = true)
    public RoleTemplateResponse getRoleTemplate(UUID appId, UUID managerId, UUID templateId) {
        appAccessGuard.requireMember(appId, managerId);

        RoleTemplate template =
                roleTemplateRepository
                        .findById(templateId)
                        .filter(t -> t.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Role template not found"));

        List<RoleTemplatePermission> rtpList =
                roleTemplatePermissionRepository.findByIdRoleTemplateId(templateId);
        List<UUID> perms = rtpList.stream().map(rtp -> rtp.getId().getPermissionId()).toList();

        return RoleTemplateResponse.builder()
                .id(template.getId())
                .appId(appId)
                .name(template.getName())
                .description(template.getDescription())
                .permissionIds(perms)
                .permissionCount(perms.size())
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .build();
    }

    @Transactional
    public RoleTemplateResponse createRoleTemplate(
            UUID appId, UUID managerId, CreateRoleTemplateRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        String trimmedName = request.getName().trim();
        validateRoleName(trimmedName);

        if (roleTemplateRepository.existsByAppIdAndName(appId, trimmedName)) {
            throw new ApiException(
                    ErrorCode.CONFLICT, "Role template name already exists: " + trimmedName);
        }

        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Application not found"));

        RoleTemplate template =
                RoleTemplate.builder()
                        .app(app)
                        .name(trimmedName)
                        .description(
                                request.getDescription() != null
                                        ? request.getDescription().trim()
                                        : null)
                        .build();

        RoleTemplate saved = roleTemplateRepository.save(template);

        List<UUID> assignedPermIds = new ArrayList<>();
        if (request.getPermissionIds() != null && !request.getPermissionIds().isEmpty()) {
            assignedPermIds = assignPermissionsInternal(app, saved, request.getPermissionIds());
        }

        auditEventService.record(
                appId,
                null,
                AuditEventType.ROLE_TEMPLATE_CREATED,
                AuditTargetType.ROLE_TEMPLATE,
                saved.getId(),
                Map.of("name", saved.getName(), "permissionCount", assignedPermIds.size()));

        log.info(
                "Created role template id={}, name={} for app={}",
                saved.getId(),
                saved.getName(),
                appId);
        return RoleTemplateResponse.builder()
                .id(saved.getId())
                .appId(appId)
                .name(saved.getName())
                .description(saved.getDescription())
                .permissionIds(assignedPermIds)
                .permissionCount(assignedPermIds.size())
                .createdAt(saved.getCreatedAt())
                .updatedAt(saved.getUpdatedAt())
                .build();
    }

    @Transactional
    public RoleTemplateResponse updateRoleTemplate(
            UUID appId, UUID managerId, UUID templateId, UpdateRoleTemplateRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        RoleTemplate template =
                roleTemplateRepository
                        .findById(templateId)
                        .filter(t -> t.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Role template not found"));

        if (request.getName() != null && !request.getName().isBlank()) {
            String trimmedName = request.getName().trim();
            if (!trimmedName.equalsIgnoreCase(template.getName())) {
                validateRoleName(trimmedName);
                if (roleTemplateRepository.existsByAppIdAndName(appId, trimmedName)) {
                    throw new ApiException(
                            ErrorCode.CONFLICT,
                            "Role template name already exists: " + trimmedName);
                }
                template.setName(trimmedName);
            }
        }

        if (request.getDescription() != null) {
            template.setDescription(request.getDescription().trim());
        }

        RoleTemplate saved = roleTemplateRepository.save(template);

        auditEventService.record(
                appId,
                null,
                AuditEventType.ROLE_TEMPLATE_UPDATED,
                AuditTargetType.ROLE_TEMPLATE,
                saved.getId(),
                Map.of("name", saved.getName()));

        List<RoleTemplatePermission> rtpList =
                roleTemplatePermissionRepository.findByIdRoleTemplateId(templateId);
        List<UUID> perms = rtpList.stream().map(rtp -> rtp.getId().getPermissionId()).toList();

        return RoleTemplateResponse.builder()
                .id(saved.getId())
                .appId(appId)
                .name(saved.getName())
                .description(saved.getDescription())
                .permissionIds(perms)
                .permissionCount(perms.size())
                .createdAt(saved.getCreatedAt())
                .updatedAt(saved.getUpdatedAt())
                .build();
    }

    @Transactional
    public void deleteRoleTemplate(UUID appId, UUID managerId, UUID templateId) {
        appAccessGuard.requireMember(appId, managerId);

        RoleTemplate template =
                roleTemplateRepository
                        .findById(templateId)
                        .filter(t -> t.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Role template not found"));

        roleTemplatePermissionRepository.deleteByIdRoleTemplateId(templateId);
        roleTemplateRepository.delete(template);

        auditEventService.record(
                appId,
                null,
                AuditEventType.ROLE_TEMPLATE_DELETED,
                AuditTargetType.ROLE_TEMPLATE,
                templateId,
                Map.of("name", template.getName()));

        log.info(
                "Deleted role template id={}, name={} for app={}",
                templateId,
                template.getName(),
                appId);
    }

    @Transactional
    public RoleTemplateResponse setPermissions(
            UUID appId, UUID managerId, UUID templateId, SetPermissionsRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        RoleTemplate template =
                roleTemplateRepository
                        .findById(templateId)
                        .filter(t -> t.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Role template not found"));

        App app = template.getApp();
        List<UUID> permIds =
                request.getPermissionIds() != null
                        ? request.getPermissionIds()
                        : Collections.emptyList();

        // 1. Delete existing bindings
        roleTemplatePermissionRepository.deleteByIdRoleTemplateId(templateId);

        // 2. Assign new bindings
        List<UUID> assigned = assignPermissionsInternal(app, template, permIds);

        auditEventService.record(
                appId,
                null,
                AuditEventType.ROLE_TEMPLATE_PERMISSIONS_UPDATED,
                AuditTargetType.ROLE_TEMPLATE,
                templateId,
                Map.of("permissionCount", assigned.size()));

        return RoleTemplateResponse.builder()
                .id(template.getId())
                .appId(appId)
                .name(template.getName())
                .description(template.getDescription())
                .permissionIds(assigned)
                .permissionCount(assigned.size())
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .build();
    }

    private List<UUID> assignPermissionsInternal(
            App app, RoleTemplate template, List<UUID> permissionIds) {
        if (permissionIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<Permission> foundPerms = permissionRepository.findAllById(permissionIds);

        // Verify every requested permission exists, belongs to app, and is ACTIVE
        if (foundPerms.size() != permissionIds.size()) {
            throw new ApiException(
                    ErrorCode.INVALID_PERMISSION, "One or more requested permissions do not exist");
        }

        for (Permission p : foundPerms) {
            if (!p.getApp().getId().equals(app.getId())
                    || p.getStatus() != PermissionStatus.ACTIVE) {
                throw new ApiException(
                        ErrorCode.INVALID_PERMISSION,
                        "Permission "
                                + p.getName()
                                + " is inactive or belongs to another application");
            }
        }

        List<RoleTemplatePermission> rtpEntities =
                foundPerms.stream().map(p -> new RoleTemplatePermission(template, p, app)).toList();

        roleTemplatePermissionRepository.saveAll(rtpEntities);
        return permissionIds;
    }

    private void validateRoleName(String name) {
        if (RESERVED_ROLE_TENANT_MANAGER.equalsIgnoreCase(name)) {
            throw new ApiException(
                    ErrorCode.RESERVED_ROLE_NAME, "TENANT_MANAGER is a reserved role name");
        }
    }
}
