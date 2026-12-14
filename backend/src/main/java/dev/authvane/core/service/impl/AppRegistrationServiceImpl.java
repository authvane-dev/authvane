package dev.authvane.core.service.impl;

import dev.authvane.core.dto.AppRegisterRequest;
import dev.authvane.core.model.App;
import dev.authvane.core.model.MailThrottleCategory;
import dev.authvane.core.model.MailThrottleScope;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.model.VerificationTokenType;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppRegistrationService;
import dev.authvane.core.service.AppResolverService;
import dev.authvane.core.service.ClientAuthenticatorService;
import dev.authvane.core.service.EmailLinkService;
import dev.authvane.core.service.EmailLinkType;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.MailService;
import dev.authvane.core.service.MailThrottleService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.PiiMasking;
import dev.authvane.core.service.VerificationOwner;
import dev.authvane.core.service.VerificationTokenService;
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
    private final SelfRegistrationSupport selfRegistrationSupport;
    private final UserRepository userRepository;
    private final VerificationTokenService verificationTokenService;
    private final PasswordService passwordService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final MailThrottleService mailThrottleService;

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
                selfRegistrationSupport.requireSelfRegistrationTenant(
                        app.getId(), request.getTenantSlug());

        String normalizedEmail =
                request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        Optional<User> existingUser =
                userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);

        if (existingUser.isEmpty()) {
            User savedUser =
                    selfRegistrationSupport.createRegisteredUser(
                            app,
                            tenant,
                            normalizedEmail,
                            passwordService.hash(request.getPassword()),
                            request.getFirstName(),
                            request.getLastName(),
                            UserStatus.PENDING_VERIFICATION,
                            null);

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

            if (!mailThrottleService.tryAcquire(
                    MailThrottleScope.app(app.getId()),
                    MailThrottleCategory.ACCOUNT_EXISTS,
                    normalizedEmail)) {
                return;
            }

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
