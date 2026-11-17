package com.company.uaa.service.auth.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.auth.AppForgotPasswordRequest;
import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.dto.common.AcceptInvitationRequest;
import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppResolverService;
import com.company.uaa.service.auth.AppAccountService;
import com.company.uaa.service.client.ClientAuthenticatorService;
import com.company.uaa.service.mail.EmailLinkService;
import com.company.uaa.service.mail.EmailLinkType;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.ratelimit.RateLimitPolicy;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.service.token.impl.VerificationTokenServiceImpl;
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
    private final RateLimiterService rateLimiter;
    private final EmailLinkService emailLinkBuilder;
    private final MailService mailSender;
    private final AuditEventService auditEventService;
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
        String rateLimitKey = app.getId().toString() + ":" + normalizedEmail;

        rateLimiter.checkAndConsume(RateLimitPolicy.PASSWORD_RESET_PER_EMAIL, rateLimitKey);

        Optional<User> userOpt = userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);
        if (userOpt.isPresent() && userOpt.get().getStatus() == UserStatus.ACTIVE) {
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
