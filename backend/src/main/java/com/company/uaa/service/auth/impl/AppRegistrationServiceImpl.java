package com.company.uaa.service.auth.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.auth.AppRegisterRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.UserRole;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppResolverService;
import com.company.uaa.service.auth.AppRegistrationService;
import com.company.uaa.service.client.ClientAuthenticatorService;
import com.company.uaa.service.mail.EmailLinkService;
import com.company.uaa.service.mail.EmailLinkType;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.ratelimit.RateLimitPolicy;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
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
    private final RateLimiterService rateLimiter;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;

    @Transactional
    public void register(
            String appSlug,
            AppRegisterRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {

        rateLimiter.checkAndConsume(RateLimitPolicy.REGISTER_PER_IP, clientIp);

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
                    normalizedEmail,
                    app.getId());
        }
    }
}
