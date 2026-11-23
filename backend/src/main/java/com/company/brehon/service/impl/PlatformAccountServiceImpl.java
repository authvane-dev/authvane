package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.AcceptInvitationRequest;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AppMembership;
import com.company.brehon.model.AppMembershipStatus;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.RevocationReason;
import com.company.brehon.model.VerificationTokenType;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.AppMembershipRepository;
import com.company.brehon.repository.RefreshTokenRepository;
import com.company.brehon.service.*;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.PasswordService;
import com.company.brehon.service.PlatformAccountService;
import com.company.brehon.service.VerificationOwner;
import com.company.brehon.service.VerificationTokenService;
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
            AppManager manager = managerOpt.get();
            String rawToken =
                    verificationTokenService.issue(
                            VerificationTokenType.PASSWORD_RESET,
                            new VerificationOwner.AppManagerOwner(manager.getId()));

            String actionUrl = emailLinkBuilder.forPlatform(EmailLinkType.RESET_PASSWORD, rawToken);
            mailSender.send(
                    new MailMessage(
                            manager.getEmail(),
                            "Brehon Platform",
                            "Reset Your Brehon Platform Password",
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
