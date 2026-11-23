package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.model.App;
import com.company.brehon.model.Role;
import com.company.brehon.model.Tenant;
import com.company.brehon.model.User;
import com.company.brehon.model.UserRole;
import com.company.brehon.model.UserStatus;
import com.company.brehon.model.VerificationTokenType;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.repository.TenantRepository;
import com.company.brehon.repository.UserRepository;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.service.EmailLinkService;
import com.company.brehon.service.EmailLinkType;
import com.company.brehon.service.MailMessage;
import com.company.brehon.service.MailService;
import com.company.brehon.service.PiiMasking;
import com.company.brehon.service.UserInvitationService;
import com.company.brehon.service.VerificationOwner;
import com.company.brehon.service.VerificationTokenService;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserInvitationServiceImpl implements UserInvitationService {

    private final UserRepository userRepository;
    private final AppRepository appRepository;
    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final VerificationTokenService verificationTokenService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;

    @Transactional
    public User inviteNewUser(
            UUID appId,
            UUID tenantId,
            String email,
            String firstName,
            String lastName,
            Collection<UUID> roleIds) {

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
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Tenant does not belong to application");
        }

        String normalizedEmail = email != null ? email.trim().toLowerCase() : "";
        if (normalizedEmail.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Email cannot be blank");
        }

        if (userRepository.existsByAppIdAndEmail(appId, normalizedEmail)) {
            throw new ApiException(
                    ErrorCode.EMAIL_ALREADY_REGISTERED,
                    "User with this email already exists in application");
        }

        User user =
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(normalizedEmail)
                        .firstName(firstName)
                        .lastName(lastName)
                        .status(UserStatus.INVITED)
                        .passwordHash(null)
                        .build();

        user = userRepository.saveAndFlush(user);

        if (roleIds != null && !roleIds.isEmpty()) {
            for (UUID roleId : roleIds) {
                Role role =
                        roleRepository
                                .findById(roleId)
                                .orElseThrow(
                                        () ->
                                                new ApiException(
                                                        ErrorCode.VALIDATION_FAILED,
                                                        "Role not found: " + roleId));
                if (!role.getTenant().getId().equals(tenantId)) {
                    throw new ApiException(
                            ErrorCode.VALIDATION_FAILED,
                            "Role does not belong to tenant: " + roleId);
                }
                UserRole userRole = new UserRole(user, role, tenant);
                userRoleRepository.save(userRole);
            }
        }

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.UserOwner(user.getId()));

        String invitationUrl =
                emailLinkBuilder.forApp(
                        app.getSlug(),
                        app.getEmailLinkBaseUrl(),
                        EmailLinkType.ACCEPT_INVITATION,
                        rawToken);

        mailSender.send(
                new MailMessage(
                        user.getEmail(),
                        app.getName(),
                        "You're invited to " + app.getName(),
                        "app-invitation.html",
                        Map.of(
                                "appName",
                                app.getName(),
                                "firstName",
                                user.getFirstName() != null ? user.getFirstName() : "",
                                "invitationUrl",
                                invitationUrl)));

        log.info(
                "Invited new user id={} email={} to app={} tenant={}",
                user.getId(),
                PiiMasking.maskEmail(normalizedEmail),
                appId,
                tenantId);
        return user;
    }

    @Transactional
    public void resendInvitation(UUID userId) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "User not found: " + userId));

        if (user.getStatus() != UserStatus.INVITED) {
            throw new ApiException(ErrorCode.CONFLICT, "User is not in INVITED status");
        }

        App app = user.getApp();

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.UserOwner(user.getId()));

        String invitationUrl =
                emailLinkBuilder.forApp(
                        app.getSlug(),
                        app.getEmailLinkBaseUrl(),
                        EmailLinkType.ACCEPT_INVITATION,
                        rawToken);

        mailSender.send(
                new MailMessage(
                        user.getEmail(),
                        app.getName(),
                        "You're invited to " + app.getName(),
                        "app-invitation.html",
                        Map.of(
                                "appName",
                                app.getName(),
                                "firstName",
                                user.getFirstName() != null ? user.getFirstName() : "",
                                "invitationUrl",
                                invitationUrl)));

        log.info(
                "Resent invitation for user id={} email={} to app={}",
                user.getId(),
                PiiMasking.maskEmail(user.getEmail()),
                app.getId());
    }
}
