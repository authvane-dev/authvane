package com.company.uaa.service.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.ApiException;
import com.company.uaa.controller.ErrorCode;
import com.company.uaa.dto.PlatformSignupRequest;
import com.company.uaa.model.AppManager;
import com.company.uaa.model.AppManagerStatus;
import com.company.uaa.model.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.*;
import com.company.uaa.service.AppProvisioningService;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.PlatformSignupService;
import com.company.uaa.service.SlugValidatorService;
import com.company.uaa.service.VerificationOwner;
import com.company.uaa.service.VerificationTokenService;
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
        private final UaaProperties uaaProperties;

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
                        AppManager manager = AppManager.builder()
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
                        String rawToken = verificationTokenService.issue(
                                        VerificationTokenType.EMAIL_VERIFICATION,
                                        new VerificationOwner.AppManagerOwner(savedManager.getId()));

                        // Send verification email
                        String actionUrl = emailLinkBuilder.forPlatform(EmailLinkType.VERIFY_EMAIL, rawToken);
                        mailSender.send(
                                        new MailMessage(
                                                        savedManager.getEmail(),
                                                        "UAA Platform",
                                                        "Verify your UAA Platform account",
                                                        "platform-verify-email",
                                                        Map.of(
                                                                        "firstName",
                                                                        savedManager.getFirstName(),
                                                                        "actionUrl",
                                                                        actionUrl)));

                        log.info(
                                        "Registered new pending AppManager id={}, email={}",
                                        savedManager.getId(),
                                        savedManager.getEmail());
                } else {
                        // Equalize response time with the new-account branch, which hashes the password
                        passwordService.hash(request.getPassword());

                        // Account already exists: Send notification email without exposing state
                        String consoleOrigin = uaaProperties.getConsoleOrigin() != null
                                        ? uaaProperties.getConsoleOrigin()
                                        : "http://localhost:4200";
                        String loginUrl = consoleOrigin + "/platform/login";
                        String resetPasswordUrl = consoleOrigin + "/platform/forgot-password";

                        mailSender.send(
                                        new MailMessage(
                                                        normalizedEmail,
                                                        "UAA Platform",
                                                        "UAA Platform: Account Already Exists",
                                                        "platform-account-exists",
                                                        Map.of(
                                                                        "loginUrl", loginUrl,
                                                                        "resetPasswordUrl", resetPasswordUrl)));

                        log.info(
                                        "Signup attempted for existing email {}; notification email dispatched",
                                        normalizedEmail);
                }
        }
}
