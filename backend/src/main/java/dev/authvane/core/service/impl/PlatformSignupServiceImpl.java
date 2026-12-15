package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.config.PlatformSignupMode;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.dto.PlatformSignupRequest;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.MailThrottleCategory;
import dev.authvane.core.model.MailThrottleScope;
import dev.authvane.core.model.VerificationTokenType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.*;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.PlatformSignupService;
import dev.authvane.core.service.SlugValidatorService;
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
public class PlatformSignupServiceImpl implements PlatformSignupService {

    private final AppManagerRepository appManagerRepository;
    private final AppRepository appRepository;
    private final AppProvisioningService appProvisioningService;
    private final SlugValidatorService slugValidator;
    private final PasswordService passwordService;
    private final VerificationTokenService verificationTokenService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final MailThrottleService mailThrottleService;
    private final AuthvaneProperties authvaneProperties;

    @Override
    public void ensureSignupOpen() {
        if (authvaneProperties.getPlatform().getSignup() == PlatformSignupMode.CLOSED) {
            throw new ApiException(
                    ErrorCode.PLATFORM_SIGNUP_DISABLED,
                    "Platform sign-up is disabled on this server");
        }
    }

    @Transactional
    public void signup(PlatformSignupRequest request, String clientIp) {
        ensureSignupOpen();

        // 2. Validate slug syntax and availability
        slugValidator.validate(request.getAppSlug());
        if (appRepository.existsBySlug(request.getAppSlug())) {
            throw new ApiException(
                    ErrorCode.SLUG_TAKEN, "App slug is already taken: " + request.getAppSlug());
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        Optional<AppManager> existing = appManagerRepository.findByEmail(normalizedEmail);

        if (existing.isEmpty()) {
            // New App Manager registration
            AppManager manager =
                    AppManager.builder()
                            .email(normalizedEmail)
                            .passwordHash(passwordService.hash(request.getPassword()))
                            .firstName(request.getFirstName().trim())
                            .lastName(request.getLastName().trim())
                            .status(AppManagerStatus.PENDING_VERIFICATION)
                            .build();

            AppManager savedManager = appManagerRepository.saveAndFlush(manager);

            // Provision default app
            appProvisioningService.createApp(
                    savedManager.getId(), request.getAppName().trim(), request.getAppSlug());

            // Issue verification token
            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.EMAIL_VERIFICATION,
                            new VerificationOwner.AppManagerOwner(savedManager.getId()));

            // Send verification email
            String actionUrl = emailLinkBuilder.forPlatform(EmailLinkType.VERIFY_EMAIL, rawToken);
            mailSender.send(
                    new MailMessage(
                            savedManager.getEmail(),
                            "Authvane Platform",
                            "Verify your Authvane Platform account",
                            "platform-verify-email",
                            Map.of(
                                    "firstName",
                                    savedManager.getFirstName(),
                                    "actionUrl",
                                    actionUrl)));

            log.info(
                    "Registered new pending AppManager id={}, email={}",
                    savedManager.getId(),
                    PiiMasking.maskEmail(savedManager.getEmail()));
        } else {
            // Equalize response time with the new-account branch, which hashes the password
            passwordService.hash(request.getPassword());

            if (!mailThrottleService.tryAcquire(
                    MailThrottleScope.platform(),
                    MailThrottleCategory.ACCOUNT_EXISTS,
                    normalizedEmail)) {
                return;
            }

            // Account already exists: Send notification email without exposing state
            String consoleOrigin =
                    authvaneProperties.getConsoleOrigin() != null
                            ? authvaneProperties.getConsoleOrigin()
                            : "http://localhost:4200";
            String loginUrl = consoleOrigin + "/platform/login";
            String resetPasswordUrl = consoleOrigin + "/platform/forgot-password";

            mailSender.send(
                    new MailMessage(
                            normalizedEmail,
                            "Authvane Platform",
                            "Authvane Platform: Account Already Exists",
                            "platform-account-exists",
                            Map.of(
                                    "loginUrl", loginUrl,
                                    "resetPasswordUrl", resetPasswordUrl)));

            log.info(
                    "Signup attempted for existing email {}; notification email dispatched",
                    PiiMasking.maskEmail(normalizedEmail));
        }
    }
}
