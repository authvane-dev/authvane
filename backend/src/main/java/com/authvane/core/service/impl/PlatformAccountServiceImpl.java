package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AcceptInvitationRequest;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AppMembership;
import com.authvane.core.model.AppMembershipStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.MailThrottleCategory;
import com.authvane.core.model.MailThrottleScope;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.VerificationTokenType;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AppMembershipRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.service.*;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.PlatformAccountService;
import com.authvane.core.service.VerificationOwner;
import com.authvane.core.service.VerificationTokenService;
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
    private final MailService mailSender;
    private final AuditEventService auditEventService;
    private final LoginLockoutService loginLockoutService;
    private final MailThrottleService mailThrottleService;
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

        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        if (managerOpt.isPresent() && managerOpt.get().getStatus() == AppManagerStatus.ACTIVE) {
            if (!mailThrottleService.tryAcquire(
                    MailThrottleScope.platform(),
                    MailThrottleCategory.PASSWORD_RESET,
                    normalizedEmail)) {
                return;
            }
            AppManager manager = managerOpt.get();
            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.PASSWORD_RESET,
                            new VerificationOwner.AppManagerOwner(manager.getId()));

            String actionUrl = emailLinkBuilder.forPlatform(EmailLinkType.RESET_PASSWORD, rawToken);
            mailSender.send(
                    new MailMessage(
                            manager.getEmail(),
                            "Authvane Platform",
                            "Reset Your Authvane Platform Password",
                            "platform-reset-password",
                            Map.of("firstName", manager.getFirstName(), "actionUrl", actionUrl)));

            log.info("Sent password reset email to AppManager id={}", manager.getId());
        } else {
            log.info(
                    "Password reset requested for nonexistent or inactive email {}",
                    PiiMasking.maskEmail(normalizedEmail));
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
        loginLockoutService.clearAppManager(manager, "PASSWORD_RESET");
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
