package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.InviteTenantManagerRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.TenantManagerResponse;
import com.company.brehon.model.App;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.BuiltInRoles;
import com.company.brehon.model.Role;
import com.company.brehon.model.Tenant;
import com.company.brehon.model.User;
import com.company.brehon.model.UserRole;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.repository.TenantRepository;
import com.company.brehon.repository.UserRepository;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.EmailLinkService;
import com.company.brehon.service.MailMessage;
import com.company.brehon.service.MailService;
import com.company.brehon.service.TenantManagerService;
import com.company.brehon.service.UserInvitationService;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
public class TenantManagerServiceImpl implements TenantManagerService {

    private final AppRepository appRepository;
    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserInvitationService userInvitationService;
    private final AuditEventService auditEventService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<TenantManagerResponse> listTenantManagers(
            UUID appId, UUID tenantId, Pageable pageable) {
        verifyTenantBelongsToApp(appId, tenantId);
        Page<UserRole> userRoles =
                userRoleRepository.findByTenantIdAndRoleName(
                        tenantId, BuiltInRoles.TENANT_MANAGER, pageable);
        List<TenantManagerResponse> content =
                userRoles.getContent().stream()
                        .map(
                                ur ->
                                        TenantManagerResponse.builder()
                                                .userId(ur.getUser().getId())
                                                .email(ur.getUser().getEmail())
                                                .firstName(ur.getUser().getFirstName())
                                                .lastName(ur.getUser().getLastName())
                                                .status(ur.getUser().getStatus())
                                                .assignedAt(ur.getCreatedAt())
                                                .build())
                        .toList();
        return PagedResponse.of(userRoles, content);
    }

    @Transactional
    public TenantManagerResponse assignOrInviteTenantManager(
            UUID appId, UUID tenantId, InviteTenantManagerRequest request) {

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

        if (!tenant.getApp().getId().equals(appId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Tenant does not belong to application");
        }

        Role tenantManagerRole =
                roleRepository
                        .findByTenantIdAndName(tenantId, BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "TENANT_MANAGER role not found for tenant: "
                                                        + tenantId));

        String email = request.getEmail().trim().toLowerCase();
        Optional<User> existingUserOpt = userRepository.findByAppIdAndEmail(appId, email);

        if (existingUserOpt.isEmpty()) {
            // Case 1: User does not exist in app -> invite user with TENANT_MANAGER role
            User user =
                    userInvitationService.inviteNewUser(
                            appId,
                            tenantId,
                            email,
                            request.getFirstName(),
                            request.getLastName(),
                            List.of(tenantManagerRole.getId()));

            auditEventService.record(
                    appId,
                    tenantId,
                    AuditEventType.TENANT_MANAGER_ASSIGNED,
                    AuditTargetType.USER,
                    user.getId(),
                    Map.of(
                            "role",
                            BuiltInRoles.TENANT_MANAGER,
                            "email",
                            email,
                            "action",
                            "INVITE_TENANT_MANAGER"));

            return TenantManagerResponse.builder()
                    .userId(user.getId())
                    .email(user.getEmail())
                    .firstName(user.getFirstName())
                    .lastName(user.getLastName())
                    .status(user.getStatus())
                    .assignedAt(clock.instant())
                    .build();
        }

        User existingUser = existingUserOpt.get();

        // Case 2: User belongs to another tenant in the same app
        if (!existingUser.getTenant().getId().equals(tenantId)) {
            throw new ApiException(
                    ErrorCode.EMAIL_IN_OTHER_TENANT,
                    "User with email '"
                            + email
                            + "' belongs to another tenant in this application");
        }

        // Case 3: User already in this tenant
        Optional<UserRole> existingRoleOpt =
                userRoleRepository.findByUserIdAndTenantIdAndRoleName(
                        existingUser.getId(), tenantId, BuiltInRoles.TENANT_MANAGER);

        if (existingRoleOpt.isPresent()) {
            throw new ApiException(
                    ErrorCode.CONFLICT, "User is already a Tenant Manager for this tenant");
        }

        // Assign TENANT_MANAGER role
        if (existingUser.getFirstName() == null && request.getFirstName() != null) {
            existingUser.setFirstName(request.getFirstName());
        }
        if (existingUser.getLastName() == null && request.getLastName() != null) {
            existingUser.setLastName(request.getLastName());
        }
        userRepository.save(existingUser);

        UserRole userRole = new UserRole(existingUser, tenantManagerRole, tenant);
        userRole = userRoleRepository.save(userRole);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_MANAGER_ASSIGNED,
                AuditTargetType.USER,
                existingUser.getId(),
                Map.of(
                        "role",
                        BuiltInRoles.TENANT_MANAGER,
                        "email",
                        existingUser.getEmail(),
                        "action",
                        "ASSIGN_TENANT_MANAGER"));

        // Send notification email
        String consoleUrl = emailLinkBuilder.loginUrlForApp(app.getSlug());

        Map<String, Object> templateVariables =
                Map.of(
                        "appName",
                        app.getName(),
                        "tenantName",
                        tenant.getName(),
                        "firstName",
                        existingUser.getFirstName() != null ? existingUser.getFirstName() : "there",
                        "consoleUrl",
                        consoleUrl);

        mailSender.send(
                new MailMessage(
                        existingUser.getEmail(),
                        app.getName(),
                        "Tenant Manager Access Granted - " + tenant.getName(),
                        "app-tenant-manager-granted.html",
                        templateVariables));

        return TenantManagerResponse.builder()
                .userId(existingUser.getId())
                .email(existingUser.getEmail())
                .firstName(existingUser.getFirstName())
                .lastName(existingUser.getLastName())
                .status(existingUser.getStatus())
                .assignedAt(
                        userRole.getCreatedAt() != null ? userRole.getCreatedAt() : clock.instant())
                .build();
    }

    @Transactional
    public void revokeTenantManager(UUID appId, UUID tenantId, UUID userId) {
        verifyTenantBelongsToApp(appId, tenantId);

        UserRole userRole =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                userId, tenantId, BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "User is not a Tenant Manager for this tenant"));

        userRoleRepository.delete(userRole);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_MANAGER_REVOKED,
                AuditTargetType.USER,
                userId,
                Map.of("role", BuiltInRoles.TENANT_MANAGER, "action", "REVOKE_TENANT_MANAGER"));
    }

    private void verifyTenantBelongsToApp(UUID appId, UUID tenantId) {
        Tenant tenant =
                tenantRepository
                        .findById(tenantId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Tenant not found: " + tenantId));
        if (!tenant.getApp().getId().equals(appId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Tenant does not belong to application");
        }
    }
}
