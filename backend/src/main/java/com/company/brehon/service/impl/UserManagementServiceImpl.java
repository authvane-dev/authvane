package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.InviteUserRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.RoleSummary;
import com.company.brehon.dto.UpdateUserRequest;
import com.company.brehon.dto.UserDetailResponse;
import com.company.brehon.dto.UserListItem;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.BuiltInRoles;
import com.company.brehon.model.RevocationReason;
import com.company.brehon.model.Role;
import com.company.brehon.model.User;
import com.company.brehon.model.UserStatus;
import com.company.brehon.repository.RefreshTokenRepository;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.repository.UserRepository;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.repository.VerificationTokenRepository;
import com.company.brehon.repository.projection.UserRoleAssignmentInfo;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.PiiMasking;
import com.company.brehon.service.TenantAccessLevel;
import com.company.brehon.service.UserInvitationService;
import com.company.brehon.service.UserManagementService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserManagementServiceImpl implements UserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final UserInvitationService userInvitationService;
    private final AuditEventService auditEventService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<UserListItem> listUsers(
            UUID appId, UUID tenantId, String query, Pageable pageable) {
        Page<User> page =
                (query == null || query.isBlank())
                        ? userRepository.findByTenantId(tenantId, pageable)
                        : userRepository.searchByTenantId(tenantId, likePattern(query), pageable);

        if (page.isEmpty()) {
            return PagedResponse.of(page, List.of());
        }

        List<UUID> userIds = page.getContent().stream().map(User::getId).toList();
        List<UserRoleAssignmentInfo> roleAssignments =
                userRoleRepository.findRolesByUserIds(userIds);

        Map<UUID, List<RoleSummary>> rolesByUser = new HashMap<>();
        for (UserRoleAssignmentInfo info : roleAssignments) {
            rolesByUser
                    .computeIfAbsent(info.userId(), k -> new ArrayList<>())
                    .add(new RoleSummary(info.roleId(), info.roleName(), info.roleDescription()));
        }

        List<UserListItem> items =
                page.getContent().stream()
                        .map(
                                user ->
                                        UserListItem.from(
                                                user,
                                                rolesByUser.getOrDefault(
                                                        user.getId(), Collections.emptyList())))
                        .toList();

        return PagedResponse.of(page, items);
    }

    @Transactional(readOnly = true)
    public UserDetailResponse getUser(UUID appId, UUID tenantId, UUID userId) {
        User user = findUserInTenant(appId, tenantId, userId);
        List<UserRoleAssignmentInfo> roleAssignments =
                userRoleRepository.findRolesByUserIds(List.of(userId));
        List<RoleSummary> roles =
                roleAssignments.stream()
                        .map(
                                info ->
                                        new RoleSummary(
                                                info.roleId(),
                                                info.roleName(),
                                                info.roleDescription()))
                        .toList();
        return UserDetailResponse.from(user, roles);
    }

    @Transactional
    public UserDetailResponse inviteUser(UUID appId, UUID tenantId, InviteUserRequest request) {
        if (request.getRoleIds() != null && !request.getRoleIds().isEmpty()) {
            for (UUID roleId : request.getRoleIds()) {
                Role role =
                        roleRepository
                                .findById(roleId)
                                .orElseThrow(
                                        () ->
                                                new ApiException(
                                                        ErrorCode.VALIDATION_FAILED,
                                                        "Role not found: " + roleId));
                if (BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(role.getName())) {
                    throw new ApiException(
                            ErrorCode.TENANT_MANAGER_ROLE_RESTRICTED,
                            "Tenant Manager role cannot be assigned via user invitation");
                }
            }
        }

        User user =
                userInvitationService.inviteNewUser(
                        appId,
                        tenantId,
                        request.getEmail(),
                        request.getFirstName(),
                        request.getLastName(),
                        request.getRoleIds());

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.USER_INVITED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        List<UserRoleAssignmentInfo> roleAssignments =
                userRoleRepository.findRolesByUserIds(List.of(user.getId()));
        List<RoleSummary> roles =
                roleAssignments.stream()
                        .map(
                                info ->
                                        new RoleSummary(
                                                info.roleId(),
                                                info.roleName(),
                                                info.roleDescription()))
                        .toList();

        return UserDetailResponse.from(user, roles);
    }

    @Transactional
    public UserDetailResponse updateUser(
            UUID appId, UUID tenantId, UUID userId, UpdateUserRequest request) {
        User user = findUserInTenant(appId, tenantId, userId);

        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName());
        }
        if (request.getMetadata() != null) {
            user.setMetadata(request.getMetadata());
        }

        user = userRepository.save(user);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.USER_UPDATED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        List<UserRoleAssignmentInfo> roleAssignments =
                userRoleRepository.findRolesByUserIds(List.of(userId));
        List<RoleSummary> roles =
                roleAssignments.stream()
                        .map(
                                info ->
                                        new RoleSummary(
                                                info.roleId(),
                                                info.roleName(),
                                                info.roleDescription()))
                        .toList();

        return UserDetailResponse.from(user, roles);
    }

    @Transactional
    public void resendInvitation(UUID appId, UUID tenantId, UUID userId) {
        User user = findUserInTenant(appId, tenantId, userId);
        userInvitationService.resendInvitation(user.getId());
    }

    @Transactional
    public void disableUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel) {
        User user = findUserInTenant(appId, tenantId, userId);

        boolean isTenantManager =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        if (isTenantManager && accessLevel != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only App Manager can disable a Tenant Manager");
        }

        Instant now = clock.instant();

        user.setStatus(UserStatus.DISABLED);
        userRepository.save(user);

        refreshTokenRepository.revokeByUserId(userId, RevocationReason.ACCOUNT_DISABLED, now);
        verificationTokenRepository.invalidateAllUnusedByUserId(userId, now);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.USER_DISABLED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        log.info(
                "Disabled user id={} email={} in app={} tenant={}",
                userId,
                PiiMasking.maskEmail(user.getEmail()),
                appId,
                tenantId);
    }

    @Transactional
    public void enableUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel) {
        User user = findUserInTenant(appId, tenantId, userId);

        boolean isTenantManager =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        if (isTenantManager && accessLevel != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only App Manager can enable a Tenant Manager");
        }

        if (user.getEmailVerifiedAt() != null) {
            user.setStatus(UserStatus.ACTIVE);
        } else {
            user.setStatus(UserStatus.PENDING_VERIFICATION);
        }

        userRepository.save(user);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.USER_ENABLED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        log.info(
                "Enabled user id={} email={} status={} in app={} tenant={}",
                userId,
                PiiMasking.maskEmail(user.getEmail()),
                user.getStatus(),
                appId,
                tenantId);
    }

    @Transactional
    public void deleteUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel) {
        User user = findUserInTenant(appId, tenantId, userId);

        boolean isTenantManager =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        if (isTenantManager && accessLevel != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only App Manager can delete a Tenant Manager");
        }

        userRoleRepository.deleteByIdUserId(userId);
        userRepository.delete(user);
        userRepository.flush();

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.USER_DELETED,
                AuditTargetType.USER,
                userId,
                Map.of("email", user.getEmail()));

        log.info(
                "Deleted user id={} email={} in app={} tenant={}",
                userId,
                PiiMasking.maskEmail(user.getEmail()),
                appId,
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

    private static String likePattern(String query) {
        String escaped =
                query.trim()
                        .toLowerCase(java.util.Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
