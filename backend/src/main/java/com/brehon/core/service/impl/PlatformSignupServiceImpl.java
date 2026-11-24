package com.brehon.core.service.impl;

import com.brehon.core.config.BrehonProperties;
import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.dto.PlatformSignupRequest;
import com.brehon.core.model.AppManager;
import com.brehon.core.model.AppManagerStatus;
import com.brehon.core.model.VerificationTokenType;
import com.brehon.core.repository.AppManagerRepository;
import com.brehon.core.repository.AppRepository;
import com.brehon.core.service.*;
import com.brehon.core.service.AppProvisioningService;
import com.brehon.core.service.PasswordService;
import com.brehon.core.service.PlatformSignupService;
import com.brehon.core.service.SlugValidatorService;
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
public class PlatformSignupServiceImpl implements PlatformSignupService {

    private final AppManagerRepository appManagerRepository;
    private final AppRepository appRepository;
    private final AppProvisioningService appProvisioningService;
    private final SlugValidatorService slugValidator;
    private final PasswordService passwordService;
    private final VerificationTokenService verificationTokenService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final BrehonProperties brehonProperties;

    @Transactional
    public void signup(PlatformSignupRequest request, String clientIp) {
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
                            "Brehon Platform",
                            "Verify your Brehon Platform account",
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

            // Account already exists: Send notification email without exposing state
            String consoleOrigin =
                    brehonProperties.getConsoleOrigin() != null
                            ? brehonProperties.getConsoleOrigin()
                            : "http://localhost:4200";
            String loginUrl = consoleOrigin + "/platform/login";
            String resetPasswordUrl = consoleOrigin + "/platform/forgot-password";

            mailSender.send(
                    new MailMessage(
                            normalizedEmail,
                            "Brehon Platform",
                            "Brehon Platform: Account Already Exists",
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
