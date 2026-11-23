package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.Permission;
import com.company.brehon.model.PermissionStatus;
import com.company.brehon.model.Role;
import com.company.brehon.model.RolePermission;
import com.company.brehon.repository.PermissionRepository;
import com.company.brehon.repository.RolePermissionRepository;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.RolePermissionService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RolePermissionServiceImpl implements RolePermissionService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final AuditEventService auditEventService;

    @Transactional
    public void assignPermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId) {
        Role role = findRoleInTenant(appId, tenantId, roleId);

        Permission permission =
                permissionRepository
                        .findById(permissionId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_PERMISSION,
                                                "Permission not found: " + permissionId));

        if (!permission.getApp().getId().equals(appId)
                || permission.getStatus() != PermissionStatus.ACTIVE) {
            throw new ApiException(
                    ErrorCode.INVALID_PERMISSION,
                    "Permission does not belong to application or is inactive");
        }

        if (rolePermissionRepository.existsByIdRoleIdAndIdPermissionId(roleId, permissionId)) {
            return; // Idempotent
        }

        RolePermission rp = new RolePermission(role, permission, role.getApp());
        rolePermissionRepository.save(rp);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.PERMISSION_GRANTED,
                AuditTargetType.ROLE,
                roleId,
                Map.of("permissionId", permissionId, "permissionName", permission.getName()));

        log.info(
                "Assigned permission {} ({}) to role {} ({}) in tenant {}",
                permission.getName(),
                permissionId,
                role.getName(),
                roleId,
                tenantId);
    }

    @Transactional
    public void revokePermission(UUID appId, UUID tenantId, UUID roleId, UUID permissionId) {
        findRoleInTenant(appId, tenantId, roleId);

        if (!rolePermissionRepository.existsByIdRoleIdAndIdPermissionId(roleId, permissionId)) {
            return; // Idempotent
        }

        rolePermissionRepository.deleteByIdRoleIdAndIdPermissionId(roleId, permissionId);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.PERMISSION_REVOKED,
                AuditTargetType.ROLE,
                roleId,
                Map.of("permissionId", permissionId));

        log.info("Revoked permission {} from role {} in tenant {}", permissionId, roleId, tenantId);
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
}
