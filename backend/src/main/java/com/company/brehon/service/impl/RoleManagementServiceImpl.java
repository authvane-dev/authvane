package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.CreateRoleRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.PermissionResponse;
import com.company.brehon.dto.RoleResponse;
import com.company.brehon.dto.UpdateRoleRequest;
import com.company.brehon.mapper.PermissionMapper;
import com.company.brehon.model.App;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.BuiltInRoles;
import com.company.brehon.model.Permission;
import com.company.brehon.model.PermissionStatus;
import com.company.brehon.model.Role;
import com.company.brehon.model.RolePermission;
import com.company.brehon.model.Tenant;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.PermissionRepository;
import com.company.brehon.repository.RolePermissionRepository;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.repository.TenantRepository;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.RoleManagementService;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
public class RoleManagementServiceImpl implements RoleManagementService {

    private final RoleRepository roleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRoleRepository userRoleRepository;
    private final TenantRepository tenantRepository;
    private final AppRepository appRepository;
    private final PermissionRepository permissionRepository;
    private final PermissionMapper permissionMapper;
    private final AuditEventService auditEventService;

    @Transactional(readOnly = true)
    public PagedResponse<RoleResponse> listRoles(UUID appId, UUID tenantId, Pageable pageable) {
        Page<Role> page = roleRepository.findByTenantId(tenantId, pageable);
        if (page.isEmpty()) {
            return PagedResponse.of(page, List.of());
        }

        List<UUID> roleIds = page.getContent().stream().map(Role::getId).toList();

        Map<UUID, Long> permCounts = new HashMap<>();
        List<Object[]> permCountRows = rolePermissionRepository.countPermissionsByRoleIds(roleIds);
        for (Object[] row : permCountRows) {
            permCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Map<UUID, Long> userCounts = new HashMap<>();
        List<Object[]> userCountRows = userRoleRepository.countUsersByRoleIds(roleIds);
        for (Object[] row : userCountRows) {
            userCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        List<RoleResponse> content =
                page.getContent().stream()
                        .map(
                                role ->
                                        toRoleResponse(
                                                role,
                                                null,
                                                permCounts.getOrDefault(role.getId(), 0L),
                                                userCounts.getOrDefault(role.getId(), 0L)))
                        .toList();

        return PagedResponse.of(page, content);
    }

    @Transactional(readOnly = true)
    public RoleResponse getRole(UUID appId, UUID tenantId, UUID roleId) {
        Role role = findRoleInTenant(appId, tenantId, roleId);

        List<RolePermission> rolePermissions = rolePermissionRepository.findByIdRoleId(roleId);
        Set<PermissionResponse> permissions =
                rolePermissions.stream()
                        .map(rp -> permissionMapper.toResponse(rp.getPermission()))
                        .collect(Collectors.toSet());

        List<Object[]> userCountRows = userRoleRepository.countUsersByRoleIds(List.of(roleId));
        long userCount =
                userCountRows.isEmpty() ? 0L : ((Number) userCountRows.get(0)[1]).longValue();

        return toRoleResponse(role, permissions, (long) permissions.size(), userCount);
    }

    @Transactional
    public RoleResponse createRole(UUID appId, UUID tenantId, CreateRoleRequest request) {
        String trimmedName = request.getName().trim();

        if (BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(trimmedName)) {
            throw new ApiException(
                    ErrorCode.RESERVED_ROLE_NAME,
                    "Cannot create role with reserved name: " + trimmedName);
        }

        if (roleRepository.existsByTenantIdAndName(tenantId, trimmedName)) {
            throw new ApiException(
                    ErrorCode.CONFLICT, "Role with name already exists in tenant: " + trimmedName);
        }

        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));
        Tenant tenant =
                tenantRepository
                        .findById(tenantId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Tenant not found: " + tenantId));

        Role role =
                Role.builder()
                        .app(app)
                        .tenant(tenant)
                        .name(trimmedName)
                        .description(
                                request.getDescription() != null
                                        ? request.getDescription().trim()
                                        : null)
                        .builtIn(false)
                        .build();

        role = roleRepository.save(role);

        Set<PermissionResponse> permissions = Collections.emptySet();
        if (request.getPermissionIds() != null && !request.getPermissionIds().isEmpty()) {
            for (UUID permId : request.getPermissionIds()) {
                Permission perm =
                        permissionRepository
                                .findById(permId)
                                .orElseThrow(
                                        () ->
                                                new ApiException(
                                                        ErrorCode.INVALID_PERMISSION,
                                                        "Permission not found: " + permId));
                if (!perm.getApp().getId().equals(appId)
                        || perm.getStatus() != PermissionStatus.ACTIVE) {
                    throw new ApiException(
                            ErrorCode.INVALID_PERMISSION,
                            "Invalid or inactive permission: " + permId);
                }
                RolePermission rp = new RolePermission(role, perm, app);
                rolePermissionRepository.save(rp);
            }
            List<RolePermission> savedPerms = rolePermissionRepository.findByIdRoleId(role.getId());
            permissions =
                    savedPerms.stream()
                            .map(rp -> permissionMapper.toResponse(rp.getPermission()))
                            .collect(Collectors.toSet());
        }

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.ROLE_CREATED,
                AuditTargetType.ROLE,
                role.getId(),
                Map.of("name", role.getName()));

        log.info("Created role id={} name={} in tenant={}", role.getId(), role.getName(), tenantId);
        return toRoleResponse(role, permissions, (long) permissions.size(), 0L);
    }

    @Transactional
    public RoleResponse updateRole(
            UUID appId, UUID tenantId, UUID roleId, UpdateRoleRequest request) {
        Role role = findRoleInTenant(appId, tenantId, roleId);

        if (request.getName() != null && !request.getName().trim().isBlank()) {
            String newName = request.getName().trim();
            if (role.isBuiltIn() && !role.getName().equalsIgnoreCase(newName)) {
                throw new ApiException(
                        ErrorCode.BUILT_IN_ROLE, "Built-in role name cannot be modified");
            }
            if (!role.getName().equalsIgnoreCase(newName)) {
                if (BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(newName)) {
                    throw new ApiException(
                            ErrorCode.RESERVED_ROLE_NAME,
                            "Cannot rename role to reserved name: " + newName);
                }
                if (roleRepository.existsByTenantIdAndName(tenantId, newName)) {
                    throw new ApiException(
                            ErrorCode.CONFLICT, "Role with name already exists: " + newName);
                }
                role.setName(newName);
            }
        }

        if (request.getDescription() != null) {
            role.setDescription(request.getDescription().trim());
        }

        role = roleRepository.save(role);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.ROLE_UPDATED,
                AuditTargetType.ROLE,
                role.getId(),
                Map.of("name", role.getName()));

        return getRole(appId, tenantId, roleId);
    }

    @Transactional
    public void deleteRole(UUID appId, UUID tenantId, UUID roleId) {
        Role role = findRoleInTenant(appId, tenantId, roleId);

        if (role.isBuiltIn()) {
            throw new ApiException(ErrorCode.BUILT_IN_ROLE, "Built-in role cannot be deleted");
        }

        Tenant tenant = role.getTenant();
        if (tenant.getDefaultRole() != null && tenant.getDefaultRole().getId().equals(roleId)) {
            tenant.setDefaultRole(null);
            tenantRepository.save(tenant);
        }

        rolePermissionRepository.deleteByIdRoleId(roleId);
        userRoleRepository.deleteByIdRoleId(roleId);
        roleRepository.delete(role);
        roleRepository.flush();

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.ROLE_DELETED,
                AuditTargetType.ROLE,
                roleId,
                Map.of("name", role.getName()));

        log.info("Deleted role id={} name={} from tenant={}", roleId, role.getName(), tenantId);
    }

    private Role findRoleInTenant(UUID appId, UUID tenantId, UUID roleId) {
        Role role =
                roleRepository
                        .findById(roleId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Role not found: " + roleId));

        if (role.getApp() == null
                || !role.getApp().getId().equals(appId)
                || role.getTenant() == null
                || !role.getTenant().getId().equals(tenantId)) {
            throw new ApiException(
                    ErrorCode.NOT_FOUND, "Role not found in specified application and tenant");
        }
        return role;
    }

    private RoleResponse toRoleResponse(
            Role role, Set<PermissionResponse> permissions, Long permissionCount, Long userCount) {
        return RoleResponse.builder()
                .id(role.getId())
                .appId(role.getApp().getId())
                .tenantId(role.getTenant().getId())
                .name(role.getName())
                .description(role.getDescription())
                .builtIn(role.isBuiltIn())
                .permissions(permissions)
                .permissionCount(permissionCount)
                .userCount(userCount)
                .createdAt(role.getCreatedAt())
                .updatedAt(role.getUpdatedAt())
                .createdBy(role.getCreatedBy())
                .updatedBy(role.getUpdatedBy())
                .build();
    }
}
