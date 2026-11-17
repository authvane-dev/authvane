package com.company.uaa.service.platform.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.common.AcceptInvitationRequest;
import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AppMembership;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppMembershipStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppMembershipRepository;
import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.mail.*;
import com.company.uaa.service.platform.PlatformAccountService;
import com.company.uaa.service.ratelimit.RateLimitPolicy;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.service.token.impl.VerificationTokenServiceImpl;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformAccountServiceImpl implements PlatformAccountService {

    private final AppManagerRepository appManagerRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenService verificationTokenService;
    private final PasswordService passwordService;
    private final EmailLinkService emailLinkBuilder;
    private final MailTemplateService mailTemplateRenderer;
    private final MailService mailSender;
    private final RateLimiterService rateLimiter;
    private final AuditEventService auditEventService;
    private final Clock clock;

    /**
     * Accepts a platform invitation, sets password and personal info, activates the manager and
     * their memberships.
     */
    @Transactional
    public void acceptInvitation(AcceptInvitationRequest request) {
        VerificationOwner owner =
                verificationTokenService.consume(VerificationTokenType.INVITATION, request.token());

        if (!(owner instanceof VerificationOwner.AppManagerOwner amo)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        AppManager manager =
                appManagerRepository
                        .findById(amo.appManagerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        if (manager.getStatus() == AppManagerStatus.DISABLED) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        if (manager.getStatus() != AppManagerStatus.ACTIVE) {
            manager.setPasswordHash(passwordService.hash(request.password()));
            manager.setFirstName(request.firstName().trim());
            manager.setLastName(request.lastName().trim());
            manager.setStatus(AppManagerStatus.ACTIVE);
            manager.setEmailVerifiedAt(clock.instant());
            appManagerRepository.save(manager);
        }

        List<AppMembership> invitedMemberships =
                appMembershipRepository.findByAppManagerIdAndStatus(
                        manager.getId(), AppMembershipStatus.INVITED);
        for (AppMembership membership : invitedMemberships) {
            membership.setStatus(AppMembershipStatus.ACTIVE);
        }
        appMembershipRepository.saveAll(invitedMemberships);

        auditEventService.record(
                null,
                null,
                AuditEventType.APP_MANAGER_INVITATION_ACCEPTED,
                AuditTargetType.APP_MANAGER,
                manager.getId(),
                Map.of("activatedMemberships", invitedMemberships.size()));

        log.info(
                "AppManager id={} successfully accepted invitation and activated {} memberships",
                manager.getId(),
                invitedMemberships.size());
    }

    /** Verifies an AppManager's email address using a single-use verification token. */
    @Transactional
    public void verifyEmail(String rawToken) {
        VerificationOwner owner =
                verificationTokenService.consume(
                        VerificationTokenType.EMAIL_VERIFICATION, rawToken);

        if (!(owner instanceof VerificationOwner.AppManagerOwner amo)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        AppManager manager =
                appManagerRepository
                        .findById(amo.appManagerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        manager.setStatus(AppManagerStatus.ACTIVE);
        manager.setEmailVerifiedAt(clock.instant());
        appManagerRepository.save(manager);

        log.info("AppManager id={} successfully verified email", manager.getId());
    }

    /** Initiates a password reset for an AppManager. */
    @Transactional
    public void forgotPassword(String email, String clientIp) {
        String normalizedEmail = email != null ? email.trim().toLowerCase() : "";
        rateLimiter.checkAndConsume(RateLimitPolicy.PASSWORD_RESET_PER_EMAIL, normalizedEmail);

        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        if (managerOpt.isPresent() && managerOpt.get().getStatus() == AppManagerStatus.ACTIVE) {
            AppManager manager = managerOpt.get();
            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.PASSWORD_RESET,
                            new VerificationOwner.AppManagerOwner(manager.getId()));

            String actionUrl = emailLinkBuilder.forPlatform(EmailLinkType.RESET_PASSWORD, rawToken);
            mailSender.send(
                    new MailMessage(
                            manager.getEmail(),
                            "UAA Platform",
                            "Reset Your UAA Platform Password",
                            "platform-reset-password",
                            Map.of("firstName", manager.getFirstName(), "actionUrl", actionUrl)));

            log.info("Sent password reset email to AppManager id={}", manager.getId());
        } else {
            log.info(
                    "Password reset requested for nonexistent or inactive email {}",
                    normalizedEmail);
        }
    }

    /** Confirms and sets a new password using a single-use password reset token. */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        VerificationOwner owner =
                verificationTokenService.consume(VerificationTokenType.PASSWORD_RESET, rawToken);

        if (!(owner instanceof VerificationOwner.AppManagerOwner amo)) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        AppManager manager =
                appManagerRepository
                        .findById(amo.appManagerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_TOKEN,
                                                VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL));

        if (manager.getStatus() != AppManagerStatus.ACTIVE) {
            throw new ApiException(
                    ErrorCode.INVALID_TOKEN, VerificationTokenServiceImpl.INVALID_TOKEN_DETAIL);
        }

        manager.setPasswordHash(passwordService.hash(newPassword));
        appManagerRepository.save(manager);

        // Revoke all existing refresh tokens for this manager
        refreshTokenRepository.revokeByAppManagerId(
                manager.getId(), RevocationReason.PASSWORD_CHANGED, clock.instant());

        // Record audit event
        auditEventService.recordInNewTransaction(
                null,
                null,
                AuditEventType.PASSWORD_CHANGED,
                AuditTargetType.APP_MANAGER,
                manager.getId(),
                Map.of("email", manager.getEmail()));

        log.info(
                "Password successfully reset and sessions revoked for AppManager id={}",
                manager.getId());
    }
}
