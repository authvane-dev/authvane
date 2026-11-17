package com.company.uaa.service.platform.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.platform.PlatformLoginService;
import com.company.uaa.service.ratelimit.RateLimitPolicy;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.company.uaa.service.token.*;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformLoginServiceImpl implements PlatformLoginService {

    private static final long REFRESH_TOKEN_TTL_SECONDS = 14 * 24 * 3600L; // 14 days

    private final AppManagerRepository appManagerRepository;
    private final PasswordService passwordService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final RateLimiterService rateLimiter;
    private final AuditEventService auditEventService;

    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse login(PlatformLoginRequest request, String clientIp) {
        String ipKey = clientIp != null ? clientIp : "unknown";
        rateLimiter.checkAndConsume(RateLimitPolicy.LOGIN_PER_IP, ipKey);

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        String accountKey = "platform:" + normalizedEmail;

        if (rateLimiter.isBlocked(RateLimitPolicy.FAILED_LOGIN_PER_ACCOUNT, accountKey)) {
            throw new ApiException(
                    ErrorCode.RATE_LIMITED,
                    "Too many failed login attempts. Please try again in 15 minutes.");
        }

        Optional<AppManager> managerOpt = appManagerRepository.findByEmail(normalizedEmail);
        String storedHash = managerOpt.map(AppManager::getPasswordHash).orElse(null);
        boolean passwordMatches = passwordService.matchesOrDummy(request.getPassword(), storedHash);

        if (!passwordMatches || managerOpt.isEmpty()) {
            rateLimiter.consume(RateLimitPolicy.FAILED_LOGIN_PER_ACCOUNT, accountKey);
            auditEventService.recordInNewTransaction(
                    null,
                    null,
                    AuditEventType.LOGIN_FAILED,
                    "APP_MANAGER",
                    managerOpt.map(AppManager::getId).orElse(null),
                    Map.of("email", normalizedEmail, "ip", ipKey));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        AppManager manager = managerOpt.get();

        if (manager.getStatus() == AppManagerStatus.PENDING_VERIFICATION) {
            throw new ApiException(
                    ErrorCode.ACCOUNT_NOT_VERIFIED, "Account email is not verified yet");
        }

        if (manager.getStatus() == AppManagerStatus.DISABLED) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account has been disabled");
        }

        // Successful authentication
        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));
        IssuedAccessToken accessToken = accessTokenIssuer.issueForAppManager(manager);

        auditEventService.recordInNewTransaction(
                null,
                null,
                AuditEventType.LOGIN_SUCCEEDED,
                "APP_MANAGER",
                manager.getId(),
                Map.of("email", normalizedEmail, "ip", ipKey));

        log.info("AppManager id={} successfully logged in to platform", manager.getId());

        return new TokenResponse(
                accessToken.tokenValue(),
                rawRefreshToken,
                "Bearer",
                accessToken.expiresInSeconds(),
                REFRESH_TOKEN_TTL_SECONDS);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse refresh(String refreshToken) {
        RotationResult rotationResult = refreshTokenService.rotate(refreshToken, null);

        if (!(rotationResult.subject() instanceof SessionSubject.AppManagerSession ams)) {
            throw new ApiException(ErrorCode.INVALID_GRANT, "Not a valid platform session");
        }

        AppManager manager =
                appManagerRepository
                        .findById(ams.appManagerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.ACCOUNT_DISABLED,
                                                "AppManager not found"));

        if (manager.getStatus() != AppManagerStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account is not active");
        }

        IssuedAccessToken newAccessToken = accessTokenIssuer.issueForAppManager(manager);
        long refreshExpiresIn =
                Math.max(
                        0,
                        Duration.between(java.time.Instant.now(), rotationResult.expiresAt())
                                .toSeconds());

        return new TokenResponse(
                newAccessToken.tokenValue(),
                rotationResult.rawRefreshToken(),
                "Bearer",
                newAccessToken.expiresInSeconds(),
                refreshExpiresIn);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revokeSession(refreshToken, RevocationReason.LOGOUT);
    }
}
