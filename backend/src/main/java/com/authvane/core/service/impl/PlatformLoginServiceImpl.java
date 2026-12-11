package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.PlatformLoginRequest;
import com.authvane.core.dto.PlatformMfaVerifyRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.MfaChallenge;
import com.authvane.core.model.MfaChallengePurpose;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.service.*;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformLoginServiceImpl implements PlatformLoginService {

    private final AppManagerRepository appManagerRepository;
    private final PasswordService passwordService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final AuditEventService auditEventService;
    private final LoginLockoutService loginLockoutService;
    private final MfaPolicyService mfaPolicyService;
    private final MfaChallengeService mfaChallengeService;
    private final MfaFactorService mfaFactorService;
    private final MailService mailService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    @Override
    public TokenResponse login(PlatformLoginRequest request, String clientIp) {
        String ipKey = clientIp != null ? clientIp : "unknown";
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        if (managerOpt.isPresent()
                && loginLockoutService.isLocked(managerOpt.get().getLockedUntil())) {
            passwordService.matchesOrDummy(request.getPassword(), null);
            auditEventService.recordInNewTransaction(
                    null,
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.APP_MANAGER,
                    managerOpt.get().getId(),
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        String storedHash = managerOpt.map(AppManager::getPasswordHash).orElse(null);
        boolean passwordMatches = passwordService.matchesOrDummy(request.getPassword(), storedHash);

        if (!passwordMatches || managerOpt.isEmpty()) {
            if (managerOpt.isPresent()) {
                loginLockoutService.recordAppManagerFailure(
                        managerOpt.get().getId(), normalizedEmail, ipKey);
            }
            auditEventService.recordInNewTransaction(
                    null,
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.APP_MANAGER,
                    managerOpt.map(AppManager::getId).orElse(null),
                    Map.of("email", normalizedEmail, "ip", ipKey));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        UUID managerId = managerOpt.get().getId();
        return transactionTemplate.execute(
                status -> startPlatformSession(managerId, storedHash, normalizedEmail, ipKey));
    }

    @Override
    public MfaSetupResponse setupPlatformMfa(String mfaToken) {
        MfaChallenge challenge =
                mfaChallengeService.requireValidPlatformChallenge(
                        mfaToken, MfaChallengePurpose.ENROLL);
        MfaOwner owner = new MfaOwner.AppManagerOwner(challenge.getAppManager().getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.REQUIRED);
        return MfaSetupResponse.builder()
                .secret(setup.secret())
                .otpauthUri(setup.otpauthUri())
                .algorithm(setup.algorithm())
                .digits(setup.digits())
                .period(setup.period())
                .build();
    }

    @Override
    public TokenResponse verifyPlatformMfa(PlatformMfaVerifyRequest request, String clientIp) {
        String ipKey = clientIp != null ? clientIp : "unknown";
        boolean hasCode = request.getCode() != null && !request.getCode().isBlank();
        boolean hasRecovery =
                request.getRecoveryCode() != null && !request.getRecoveryCode().isBlank();
        if (hasCode == hasRecovery) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "Provide either a verification code or a recovery code");
        }

        MfaChallenge challenge =
                mfaChallengeService.requireValidPlatformChallenge(request.getMfaToken(), null);
        UUID challengeId = challenge.getId();
        UUID managerId = challenge.getAppManager().getId();
        MfaChallengePurpose purpose = challenge.getPurpose();

        AppManager manager =
                appManagerRepository
                        .findById(managerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT,
                                                "Invalid or expired MFA token"));
        String normalizedEmail = manager.getEmail().toLowerCase();

        if (loginLockoutService.isLocked(manager.getLockedUntil())) {
            mfaChallengeService.consumeInNewTransaction(challengeId);
            auditEventService.recordInNewTransaction(
                    null,
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.APP_MANAGER,
                    managerId,
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        if (manager.getStatus() == AppManagerStatus.DISABLED) {
            mfaChallengeService.consumeInNewTransaction(challengeId);
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account has been disabled");
        }

        MfaOwner owner = new MfaOwner.AppManagerOwner(managerId);

        if (purpose == MfaChallengePurpose.ENROLL) {
            if (hasRecovery) {
                throw new ApiException(
                        ErrorCode.INVALID_MFA_CODE, "Recovery code cannot be used to finish setup");
            }
            List<String> recoveryCodes;
            try {
                recoveryCodes = mfaFactorService.confirm(owner, request.getCode());
            } catch (ApiException ex) {
                if (ex.getErrorCode() == ErrorCode.INVALID_MFA_CODE) {
                    handleMfaFailure(challengeId, managerId, normalizedEmail, ipKey);
                }
                throw ex;
            }
            return transactionTemplate.execute(
                    status -> {
                        mfaChallengeService.consume(challengeId);
                        AppManager freshManager =
                                appManagerRepository.findById(managerId).orElseThrow();
                        return issuePlatformSession(
                                freshManager, normalizedEmail, ipKey, "TOTP", recoveryCodes);
                    });
        }

        if (hasCode) {
            boolean verified = mfaFactorService.verifyTotp(owner, request.getCode());
            if (!verified) {
                handleMfaFailure(challengeId, managerId, normalizedEmail, ipKey);
                throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid verification code");
            }
            return transactionTemplate.execute(
                    status -> {
                        mfaChallengeService.consume(challengeId);
                        AppManager freshManager =
                                appManagerRepository.findById(managerId).orElseThrow();
                        return issuePlatformSession(
                                freshManager, normalizedEmail, ipKey, "TOTP", null);
                    });
        }

        OptionalInt remaining =
                mfaFactorService.verifyAndConsumeRecoveryCode(owner, request.getRecoveryCode());
        if (remaining.isEmpty()) {
            handleMfaFailure(challengeId, managerId, normalizedEmail, ipKey);
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid recovery code");
        }

        int remainingCount = remaining.getAsInt();
        return transactionTemplate.execute(
                status -> {
                    mfaChallengeService.consume(challengeId);
                    AppManager freshManager =
                            appManagerRepository.findById(managerId).orElseThrow();
                    auditEventService.record(
                            null,
                            null,
                            AuditEventType.MFA_RECOVERY_CODE_USED,
                            AuditTargetType.APP_MANAGER,
                            managerId,
                            Map.of("remaining", remainingCount));
                    sendRecoveryCodeUsedEmail(freshManager, remainingCount);
                    return issuePlatformSession(
                            freshManager, normalizedEmail, ipKey, "RECOVERY_CODE", null);
                });
    }

    private void handleMfaFailure(
            UUID challengeId, UUID managerId, String normalizedEmail, String ipKey) {
        mfaChallengeService.recordFailedAttemptInNewTransaction(challengeId);
        loginLockoutService.recordAppManagerFailure(managerId, normalizedEmail, ipKey);
        appManagerRepository
                .findById(managerId)
                .ifPresent(
                        reloaded -> {
                            if (loginLockoutService.isLocked(reloaded.getLockedUntil())) {
                                mfaChallengeService.consumeInNewTransaction(challengeId);
                            }
                        });
        auditEventService.recordInNewTransaction(
                null,
                null,
                AuditEventType.LOGIN_FAILED,
                AuditTargetType.APP_MANAGER,
                managerId,
                Map.of("email", normalizedEmail, "ip", ipKey, "reason", "MFA_INVALID_CODE"));
    }

    private TokenResponse startPlatformSession(
            UUID managerId, String verifiedHash, String normalizedEmail, String ipKey) {
        AppManager manager =
                appManagerRepository
                        .findById(managerId)
                        .filter(m -> verifiedHash.equals(m.getPasswordHash()))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CREDENTIALS,
                                                "Invalid email or password"));

        if (loginLockoutService.isLocked(manager.getLockedUntil())) {
            auditEventService.recordInNewTransaction(
                    null,
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.APP_MANAGER,
                    manager.getId(),
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        if (manager.getStatus() == AppManagerStatus.PENDING_VERIFICATION) {
            throw new ApiException(
                    ErrorCode.ACCOUNT_NOT_VERIFIED, "Account email is not verified yet");
        }

        if (manager.getStatus() == AppManagerStatus.DISABLED) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account has been disabled");
        }

        MfaOutcome outcome =
                mfaPolicyService.evaluateAfterFirstFactor(
                        new MfaOwner.AppManagerOwner(manager.getId()),
                        MfaFirstFactorContext.platformPassword());
        if (!(outcome instanceof MfaOutcome.IssueTokens)) {
            throw mfaPolicyService.toChallengeException(outcome);
        }

        return issuePlatformSession(manager, normalizedEmail, ipKey, null, null);
    }

    private TokenResponse issuePlatformSession(
            AppManager manager,
            String normalizedEmail,
            String ipKey,
            String mfaMethod,
            List<String> mfaRecoveryCodes) {
        loginLockoutService.recordAppManagerSuccess(manager);

        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));
        IssuedAccessToken accessToken = accessTokenIssuer.issueForAppManager(manager);

        Map<String, Object> auditDetails = new HashMap<>();
        auditDetails.put("email", normalizedEmail);
        auditDetails.put("ip", ipKey);
        if (mfaMethod != null) {
            auditDetails.put("mfa", mfaMethod);
        }
        auditEventService.recordInNewTransaction(
                null,
                null,
                AuditEventType.LOGIN_SUCCEEDED,
                AuditTargetType.APP_MANAGER,
                manager.getId(),
                auditDetails);

        log.info("AppManager id={} successfully logged in to platform", manager.getId());

        return new TokenResponse(
                accessToken.tokenValue(),
                rawRefreshToken,
                "Bearer",
                accessToken.expiresInSeconds(),
                authvaneProperties.getTokens().getRefreshTokenTtl().toSeconds(),
                mfaRecoveryCodes);
    }

    private void sendRecoveryCodeUsedEmail(AppManager manager, int remaining) {
        String firstName =
                manager.getFirstName() != null && !manager.getFirstName().isBlank()
                        ? manager.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        manager.getEmail(),
                        authvaneProperties.getMail().getPlatformName(),
                        "Recovery code used on your account",
                        "platform-mfa-recovery-code-used",
                        Map.of(
                                "firstName", firstName,
                                "platformName", authvaneProperties.getMail().getPlatformName(),
                                "remaining", remaining)));
    }

    @Override
    @Transactional(readOnly = true)
    public TokenResponse refresh(String refreshToken) {
        RotationResult rotationResult = refreshTokenService.rotate(refreshToken, null, null);

        SessionSubject.AppManagerSession ams =
                (SessionSubject.AppManagerSession) rotationResult.subject();

        AppManager manager =
                appManagerRepository
                        .findById(ams.appManagerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.ACCOUNT_DISABLED,
                                                "AppManager not found"));

        IssuedAccessToken newAccessToken = accessTokenIssuer.issueForAppManager(manager);
        long refreshExpiresIn =
                Math.max(
                        0,
                        Duration.between(clock.instant(), rotationResult.expiresAt()).toSeconds());

        return new TokenResponse(
                newAccessToken.tokenValue(),
                rotationResult.rawRefreshToken(),
                "Bearer",
                newAccessToken.expiresInSeconds(),
                refreshExpiresIn);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revokeSession(refreshToken, RevocationReason.LOGOUT, null);
    }
}
