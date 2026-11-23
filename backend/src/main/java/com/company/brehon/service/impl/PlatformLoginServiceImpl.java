package com.company.brehon.service.impl;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.PlatformLoginRequest;
import com.company.brehon.dto.TokenResponse;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.RevocationReason;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.service.*;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.PasswordService;
import com.company.brehon.service.PlatformLoginService;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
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
    private final BrehonProperties brehonProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public TokenResponse login(PlatformLoginRequest request, String clientIp) {
        String ipKey = clientIp != null ? clientIp : "unknown";
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        String storedHash = managerOpt.map(AppManager::getPasswordHash).orElse(null);
        boolean passwordMatches = passwordService.matchesOrDummy(request.getPassword(), storedHash);

        if (!passwordMatches || managerOpt.isEmpty()) {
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

        if (manager.getStatus() == AppManagerStatus.PENDING_VERIFICATION) {
            throw new ApiException(
                    ErrorCode.ACCOUNT_NOT_VERIFIED, "Account email is not verified yet");
        }

        if (manager.getStatus() == AppManagerStatus.DISABLED) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account has been disabled");
        }

        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));
        IssuedAccessToken accessToken = accessTokenIssuer.issueForAppManager(manager);

        auditEventService.recordInNewTransaction(
                null,
                null,
                AuditEventType.LOGIN_SUCCEEDED,
                AuditTargetType.APP_MANAGER,
                manager.getId(),
                Map.of("email", normalizedEmail, "ip", ipKey));

        log.info("AppManager id={} successfully logged in to platform", manager.getId());

        return new TokenResponse(
                accessToken.tokenValue(),
                rawRefreshToken,
                "Bearer",
                accessToken.expiresInSeconds(),
                brehonProperties.getTokens().getRefreshTokenTtl().toSeconds());
    }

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

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revokeSession(refreshToken, RevocationReason.LOGOUT, null);
    }
}
