package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.model.VerificationTokenType;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.EmailLinkService;
import com.authvane.core.service.EmailLinkType;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.PiiMasking;
import com.authvane.core.service.UserInvitationService;
import com.authvane.core.service.VerificationOwner;
import com.authvane.core.service.VerificationTokenService;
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
