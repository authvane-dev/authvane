package com.brehon.core.service.impl;

import com.brehon.core.config.BrehonProperties;
import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.dto.AppLoginRequest;
import com.brehon.core.dto.AppRefreshRequest;
import com.brehon.core.dto.TokenResponse;
import com.brehon.core.model.App;
import com.brehon.core.model.AuditEventType;
import com.brehon.core.model.AuditTargetType;
import com.brehon.core.model.Client;
import com.brehon.core.model.RevocationReason;
import com.brehon.core.model.Tenant;
import com.brehon.core.model.TenantStatus;
import com.brehon.core.model.User;
import com.brehon.core.model.UserStatus;
import com.brehon.core.repository.ClientRepository;
import com.brehon.core.repository.UserRepository;
import com.brehon.core.repository.UserRoleRepository;
import com.brehon.core.service.AccessTokenIssuerService;
import com.brehon.core.service.AppLoginService;
import com.brehon.core.service.AppResolverService;
import com.brehon.core.service.AuditEventService;
import com.brehon.core.service.AuthenticatedClient;
import com.brehon.core.service.ClientAuthenticatorService;
import com.brehon.core.service.IssuedAccessToken;
import com.brehon.core.service.PasswordService;
import com.brehon.core.service.RefreshTokenService;
import com.brehon.core.service.RotationResult;
import com.brehon.core.service.SessionSubject;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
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
public class AppLoginServiceImpl implements AppLoginService {

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordService passwordService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final AuditEventService auditEventService;
    private final BrehonProperties brehonProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public TokenResponse login(
            String appSlug,
            AppLoginRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {

        String ipKey = clientIp != null ? clientIp : "unknown";

        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.getClientId(), authorizationHeader, originHeader);

        String normalizedEmail =
                request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";

        Optional<User> userOpt = userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);
        String storedHash = userOpt.map(User::getPasswordHash).orElse(null);
        boolean passwordMatches = passwordService.matchesOrDummy(request.getPassword(), storedHash);

        if (!passwordMatches || userOpt.isEmpty()) {
            auditEventService.recordInNewTransaction(
                    app.getId(),
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.USER,
                    userOpt.map(User::getId).orElse(null),
                    Map.of("email", normalizedEmail, "ip", ipKey));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        UUID userId = userOpt.get().getId();
        return transactionTemplate.execute(
                status ->
                        startUserSession(
                                appSlug,
                                app,
                                authClient,
                                userId,
                                storedHash,
                                normalizedEmail,
                                ipKey));
    }

    private TokenResponse startUserSession(
            String appSlug,
            App app,
            AuthenticatedClient authClient,
            UUID userId,
            String verifiedHash,
            String normalizedEmail,
            String ipKey) {
        User user =
                userRepository
                        .findById(userId)
                        .filter(u -> verifiedHash.equals(u.getPasswordHash()))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CREDENTIALS,
                                                "Invalid email or password"));

        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            throw new ApiException(
                    ErrorCode.ACCOUNT_NOT_VERIFIED, "Account email is not verified yet");
        }

        if (user.getStatus() == UserStatus.DISABLED
                || (user.getTenant() != null
                        && user.getTenant().getStatus() == TenantStatus.INACTIVE)) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account or tenant is disabled");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
        Tenant tenant = user.getTenant();
        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.UserSession(
                                user.getId(), app.getId(), tenant.getId(), clientEntity.getId()));

        IssuedAccessToken accessToken =
                accessTokenIssuer.issueForUser(user, app, tenant, clientEntity, roleNames);

        auditEventService.recordInNewTransaction(
                app.getId(),
                tenant.getId(),
                AuditEventType.LOGIN_SUCCEEDED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", normalizedEmail, "ip", ipKey));

        log.info("User id={} successfully logged in to app slug={}", user.getId(), appSlug);

        return new TokenResponse(
                accessToken.tokenValue(),
                rawRefreshToken,
                "Bearer",
                accessToken.expiresInSeconds(),
                brehonProperties.getTokens().getRefreshTokenTtl().toSeconds());
    }

    @Transactional(readOnly = true)
    public TokenResponse refresh(
            String appSlug,
            AppRefreshRequest request,
            String authorizationHeader,
            String originHeader) {

        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.getClientId(), authorizationHeader, originHeader);

        RotationResult rotationResult =
                refreshTokenService.rotate(
                        request.getRefreshToken(), authClient.clientId(), app.getId());

        SessionSubject.UserSession us = (SessionSubject.UserSession) rotationResult.subject();

        User user =
                userRepository
                        .findById(us.userId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.ACCOUNT_DISABLED, "User not found"));

        Tenant tenant = user.getTenant();

        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());
        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        IssuedAccessToken newAccessToken =
                accessTokenIssuer.issueForUser(user, app, tenant, clientEntity, roleNames);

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
    public void logout(
            String appSlug,
            AppRefreshRequest request,
            String authorizationHeader,
            String originHeader) {

        App app = appResolver.requireActiveBySlug(appSlug);
        clientAuthenticator.authenticate(
                app.getId(), request.getClientId(), authorizationHeader, originHeader);

        refreshTokenService.revokeSession(
                request.getRefreshToken(), RevocationReason.LOGOUT, app.getId());
    }
}
