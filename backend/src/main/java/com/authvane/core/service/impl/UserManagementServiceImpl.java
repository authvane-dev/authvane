package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.InviteUserRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.RoleSummary;
import com.authvane.core.dto.UpdateUserRequest;
import com.authvane.core.dto.UserDetailResponse;
import com.authvane.core.dto.UserListItem;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.model.MfaFactorStatus;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.Role;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.repository.projection.UserRoleAssignmentInfo;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.LoginLockoutService;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.PiiMasking;
import com.authvane.core.service.TenantAccessLevel;
import com.authvane.core.service.UserInvitationService;
import com.authvane.core.service.UserManagementService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private final LoginLockoutService loginLockoutService;
    private final MfaFactorRepository mfaFactorRepository;
    private final MfaFactorService mfaFactorService;
    private final MailService mailService;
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
        Set<UUID> mfaEnabledUserIds =
                new HashSet<>(
                        mfaFactorRepository.findUserIdsWithStatus(userIds, MfaFactorStatus.ACTIVE));

        Map<UUID, List<RoleSummary>> rolesByUser = new HashMap<>();
        for (UserRoleAssignmentInfo info : roleAssignments) {
            rolesByUser
                    .computeIfAbsent(info.userId(), k -> new ArrayList<>())
                    .add(new RoleSummary(info.roleId(), info.roleName(), info.roleDescription()));
        }

        Instant now = clock.instant();
        List<UserListItem> items =
                page.getContent().stream()
                        .map(
                                user ->
                                        UserListItem.from(
                                                user,
                                                rolesByUser.getOrDefault(
                                                        user.getId(), Collections.emptyList()),
                                                now,
                                                mfaEnabledUserIds.contains(user.getId())))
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
        boolean mfaEnabled =
                mfaFactorService.hasActiveFactor(new MfaOwner.UserOwner(appId, user.getId()));
        return UserDetailResponse.from(user, roles, clock.instant(), mfaEnabled);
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

        boolean mfaEnabled =
                mfaFactorService.hasActiveFactor(new MfaOwner.UserOwner(appId, user.getId()));
        return UserDetailResponse.from(user, roles, clock.instant(), mfaEnabled);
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

        boolean mfaEnabled =
                mfaFactorService.hasActiveFactor(new MfaOwner.UserOwner(appId, user.getId()));
        return UserDetailResponse.from(user, roles, clock.instant(), mfaEnabled);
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
    public void unlockUser(UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel) {
        User user = findUserInTenant(appId, tenantId, userId);

        boolean isTenantManager =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        if (isTenantManager && accessLevel != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only App Manager can unlock a Tenant Manager");
        }

        loginLockoutService.clearUser(user, appId, tenantId, "MANUAL");
        userRepository.save(user);

        log.info(
                "Unlocked user id={} email={} in app={} tenant={}",
                userId,
                PiiMasking.maskEmail(user.getEmail()),
                appId,
                tenantId);
    }

    @Transactional
    public void resetUserMfa(
            UUID appId, UUID tenantId, UUID userId, TenantAccessLevel accessLevel) {
        User user = findUserInTenant(appId, tenantId, userId);

        boolean isTenantManager =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        if (isTenantManager && accessLevel != TenantAccessLevel.APP_MANAGER) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN, "Only App Manager can reset MFA for a Tenant Manager");
        }

        boolean removed =
                mfaFactorService.reset(new MfaOwner.UserOwner(appId, userId), "MANAGER_RESET");
        if (!removed) {
            return;
        }

        String appName = user.getApp() != null ? user.getApp().getName() : "Authvane";
        String firstName =
                user.getFirstName() != null && !user.getFirstName().isBlank()
                        ? user.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        user.getEmail(),
                        appName,
                        "Two-step verification turned off",
                        "app-mfa-disabled",
                        Map.of(
                                "firstName", firstName,
                                "appName", appName,
                                "reason", "MANAGER_RESET")));

        log.info(
                "Reset MFA for user id={} email={} in app={} tenant={}",
                userId,
                PiiMasking.maskEmail(user.getEmail()),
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
