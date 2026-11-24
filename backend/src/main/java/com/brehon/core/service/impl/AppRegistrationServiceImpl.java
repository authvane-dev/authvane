package com.brehon.core.service.impl;

import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.dto.AppRegisterRequest;
import com.brehon.core.model.App;
import com.brehon.core.model.Tenant;
import com.brehon.core.model.TenantStatus;
import com.brehon.core.model.User;
import com.brehon.core.model.UserRole;
import com.brehon.core.model.UserStatus;
import com.brehon.core.model.VerificationTokenType;
import com.brehon.core.repository.TenantRepository;
import com.brehon.core.repository.UserRepository;
import com.brehon.core.repository.UserRoleRepository;
import com.brehon.core.service.AppRegistrationService;
import com.brehon.core.service.AppResolverService;
import com.brehon.core.service.ClientAuthenticatorService;
import com.brehon.core.service.EmailLinkService;
import com.brehon.core.service.EmailLinkType;
import com.brehon.core.service.MailMessage;
import com.brehon.core.service.MailService;
import com.brehon.core.service.PasswordService;
import com.brehon.core.service.PiiMasking;
import com.brehon.core.service.VerificationOwner;
import com.brehon.core.service.VerificationTokenService;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppRegistrationServiceImpl implements AppRegistrationService {

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final VerificationTokenService verificationTokenService;
    private final PasswordService passwordService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;

    @Transactional
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {

        App app = appResolver.requireActiveBySlug(appSlug);
        clientAuthenticator.authenticate(
                app.getId(), request.getClientId(), authorizationHeader, originHeader);

        Tenant tenant =
                tenantRepository
                        .findByAppIdAndSlug(app.getId(), request.getTenantSlug())
                        .orElseThrow(
                                () -> new ApiException(ErrorCode.NOT_FOUND, "Tenant not found"));

        if (tenant.getStatus() == TenantStatus.INACTIVE || !tenant.isSelfRegistrationEnabled()) {
            throw new ApiException(
                    ErrorCode.SELF_REGISTRATION_DISABLED,
                    "Self-registration is disabled for this tenant");
        }

        String normalizedEmail =
                request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        Optional<User> existingUser =
                userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);

        if (existingUser.isEmpty()) {
            User newUser =
                    User.builder()
                            .app(app)
                            .tenant(tenant)
                            .email(normalizedEmail)
                            .passwordHash(passwordService.hash(request.getPassword()))
                            .firstName(request.getFirstName())
                            .lastName(request.getLastName())
                            .status(UserStatus.PENDING_VERIFICATION)
                            .build();

            User savedUser = userRepository.save(newUser);

            if (tenant.getDefaultRole() != null) {
                UserRole userRole = new UserRole(savedUser, tenant.getDefaultRole(), tenant);
                userRoleRepository.save(userRole);
            }

            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.EMAIL_VERIFICATION,
                            new VerificationOwner.UserOwner(savedUser.getId()));

            String verifyUrl =
                    emailLinkBuilder.forApp(
                            app.getSlug(),
                            app.getEmailLinkBaseUrl(),
                            EmailLinkType.VERIFY_EMAIL,
                            rawToken);

            mailSender.send(
                    new MailMessage(
                            savedUser.getEmail(),
                            app.getName(),
                            "Verify your email",
                            "app-verify-email.html",
                            Map.of(
                                    "appName",
                                    app.getName(),
                                    "firstName",
                                    savedUser.getFirstName() != null
                                            ? savedUser.getFirstName()
                                            : "",
                                    "actionUrl",
                                    verifyUrl)));

            log.info(
                    "Registered new pending-verification user id={} in app={}, tenant={}",
                    savedUser.getId(),
                    app.getId(),
                    tenant.getId());
        } else {
            // Equalize response time with the new-account branch, which hashes the password
            passwordService.hash(request.getPassword());

            String loginUrl = emailLinkBuilder.loginUrlForApp(app.getSlug());
            String resetPasswordUrl =
                    emailLinkBuilder.urlForApp(
                            app.getSlug(),
                            app.getEmailLinkBaseUrl(),
                            EmailLinkType.FORGOT_PASSWORD);

            mailSender.send(
                    new MailMessage(
                            normalizedEmail,
                            app.getName(),
                            "Account Already Exists",
                            "app-account-exists.html",
                            Map.of(
                                    "appName", app.getName(),
                                    "loginUrl", loginUrl,
                                    "resetPasswordUrl", resetPasswordUrl)));

            log.info(
                    "Registration attempt with existing email={} in app={}",
                    PiiMasking.maskEmail(normalizedEmail),
                    app.getId());
        }
    }
}
