package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.BuiltInRoles;
import dev.authvane.core.model.Role;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserRole;
import dev.authvane.core.repository.RoleRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.repository.UserRoleRepository;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.UserRoleService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserRoleServiceImpl implements UserRoleService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditEventService auditEventService;

    @Transactional
    public void assignRole(UUID appId, UUID tenantId, UUID userId, UUID roleId) {
        User user = findUserInTenant(appId, tenantId, userId);
        Role role = findRoleInTenant(appId, tenantId, roleId);

        if (BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(role.getName())) {
            throw new ApiException(
                    ErrorCode.TENANT_MANAGER_ROLE_RESTRICTED,
                    "Tenant Manager role cannot be assigned via this endpoint");
        }

        if (userRoleRepository.existsByIdUserIdAndIdRoleId(userId, roleId)) {
            return; // Idempotent
        }

        UserRole userRole = new UserRole(user, role, user.getTenant());
        userRoleRepository.save(userRole);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.ROLE_ASSIGNED,
                AuditTargetType.USER,
                userId,
                Map.of("roleId", roleId, "roleName", role.getName()));

        log.info(
                "Assigned role {} ({}) to user {} in tenant {}",
                role.getName(),
                roleId,
                userId,
                tenantId);
    }

    @Transactional
    public void revokeRole(UUID appId, UUID tenantId, UUID userId, UUID roleId) {
        User user = findUserInTenant(appId, tenantId, userId);
        Role role = findRoleInTenant(appId, tenantId, roleId);

        if (BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(role.getName())) {
            throw new ApiException(
                    ErrorCode.TENANT_MANAGER_ROLE_RESTRICTED,
                    "Tenant Manager role cannot be revoked via this endpoint");
        }

        if (!userRoleRepository.existsByIdUserIdAndIdRoleId(userId, roleId)) {
            return; // Idempotent
        }

        userRoleRepository.deleteByIdUserIdAndIdRoleId(userId, roleId);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.ROLE_REVOKED,
                AuditTargetType.USER,
                userId,
                Map.of("roleId", roleId, "roleName", role.getName()));

        log.info(
                "Revoked role {} ({}) from user {} in tenant {}",
                role.getName(),
                roleId,
                userId,
                tenantId);
    }

    private User findUserInTenant(UUID appId, UUID tenantId, UUID userId) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "User not found: " + userId));

        if (user.getApp() == null
                || !user.getApp().getId().equals(appId)
                || user.getTenant() == null
                || !user.getTenant().getId().equals(tenantId)) {
            throw new ApiException(
                    ErrorCode.NOT_FOUND, "User not found in specified application and tenant");
        }
        return user;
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
