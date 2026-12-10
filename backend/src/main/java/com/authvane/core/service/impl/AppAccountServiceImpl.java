package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AcceptInvitationRequest;
import com.authvane.core.dto.AppForgotPasswordRequest;
import com.authvane.core.dto.PasswordResetConfirmRequest;
import com.authvane.core.dto.VerifyEmailRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.MailThrottleCategory;
import com.authvane.core.model.MailThrottleScope;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.model.VerificationTokenType;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AppAccountService;
import com.authvane.core.service.AppResolverService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.ClientAuthenticatorService;
import com.authvane.core.service.EmailLinkService;
import com.authvane.core.service.EmailLinkType;
import com.authvane.core.service.LoginLockoutService;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.MailThrottleService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.VerificationOwner;
import com.authvane.core.service.VerificationTokenService;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAccountServiceImpl implements AppAccountService {

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenService verificationTokenService;
    private final PasswordService passwordService;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final AuditEventService auditEventService;
    private final LoginLockoutService loginLockoutService;
    private final MailThrottleService mailThrottleService;
    private final Clock clock;

    @Transactional
    public void forgotPassword(
            String appSlug,
            AppForgotPasswordRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {

        App app = appResolver.requireActiveBySlug(appSlug);
        clientAuthenticator.authenticate(
                app.getId(), request.getClientId(), authorizationHeader, originHeader);

        String normalizedEmail =
                request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";

        Optional<User> userOpt = userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);
        if (userOpt.isPresent() && userOpt.get().getStatus() == UserStatus.ACTIVE) {
            if (!mailThrottleService.tryAcquire(
                    MailThrottleScope.app(app.getId()),
                    MailThrottleCategory.PASSWORD_RESET,
                    normalizedEmail)) {
                return;
            }
            User user = userOpt.get();
            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.PASSWORD_RESET,
                            new VerificationOwner.UserOwner(user.getId()));

            String actionUrl =
                    emailLinkBuilder.forApp(
                            app.getSlug(),
                            app.getEmailLinkBaseUrl(),
                            EmailLinkType.RESET_PASSWORD,
                            rawToken);

            mailSender.send(
                    new MailMessage(
                            user.getEmail(),
                            app.getName(),
                            "Reset your password",
                            "app-reset-password.html",
                            Map.of(
                                    "appName",
                                    app.getName(),
                                    "firstName",
                                    user.getFirstName() != null ? user.getFirstName() : "",
                                    "actionUrl",
                                    actionUrl)));

            log.info(
                    "Sent password reset link for user id={} in app={}", user.getId(), app.getId());
        }
    }

    @Transactional
    public void resetPassword(String appSlug, PasswordResetConfirmRequest request) {
        App app = appResolver.requireActiveBySlug(appSlug);

        VerificationOwner owner =
                verificationTokenService.consume(
                        VerificationTokenType.PASSWORD_RESET, request.getToken());

        if (!(owner instanceof VerificationOwner.UserOwner userOwner)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        User user =
                userRepository
                        .findById(userOwner.userId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        if (!user.getApp().getId().equals(app.getId())) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        user.setPasswordHash(passwordService.hash(request.getNewPassword()));
        loginLockoutService.clearUser(
                user,
                app.getId(),
                user.getTenant() != null ? user.getTenant().getId() : null,
                "PASSWORD_RESET");
        userRepository.save(user);

        refreshTokenRepository.revokeByUserId(
                user.getId(), RevocationReason.PASSWORD_CHANGED, clock.instant());

        auditEventService.recordInNewTransaction(
                app.getId(),
                user.getTenant() != null ? user.getTenant().getId() : null,
                AuditEventType.PASSWORD_CHANGED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        log.info("Password successfully reset for user id={} in app={}", user.getId(), app.getId());
    }

    @Transactional
    public void acceptInvitation(String appSlug, AcceptInvitationRequest request) {
        App app = appResolver.requireActiveBySlug(appSlug);

        VerificationOwner owner =
                verificationTokenService.consume(VerificationTokenType.INVITATION, request.token());

        if (!(owner instanceof VerificationOwner.UserOwner userOwner)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        User user =
                userRepository
                        .findById(userOwner.userId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        if (!user.getApp().getId().equals(app.getId())) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        if (user.getStatus() != UserStatus.INVITED) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        user.setPasswordHash(passwordService.hash(request.password()));
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerifiedAt(clock.instant());
        userRepository.save(user);

        auditEventService.record(
                app.getId(),
                user.getTenant().getId(),
                AuditEventType.USER_INVITATION_ACCEPTED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", user.getEmail()));

        log.info("Invitation accepted for user id={} in app={}", user.getId(), app.getId());
    }

    @Transactional
    public void verifyEmail(String appSlug, VerifyEmailRequest request) {
        App app = appResolver.requireActiveBySlug(appSlug);

        VerificationOwner owner =
                verificationTokenService.consume(
                        VerificationTokenType.EMAIL_VERIFICATION, request.getToken());

        if (!(owner instanceof VerificationOwner.UserOwner userOwner)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        User user =
                userRepository
                        .findById(userOwner.userId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        if (!user.getApp().getId().equals(app.getId())) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        if (user.getStatus() != UserStatus.DISABLED) {
            user.setStatus(UserStatus.ACTIVE);
        }
        user.setEmailVerifiedAt(clock.instant());
        userRepository.save(user);

        log.info("Email verified for user id={} in app={}", user.getId(), app.getId());
    }
}
