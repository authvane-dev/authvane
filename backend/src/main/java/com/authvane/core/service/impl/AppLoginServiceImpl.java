package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AppLogoutRequest;
import com.authvane.core.dto.LogoutResponse;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.RefreshTokenGrantRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.Client;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.RefreshToken;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppLoginService;
import com.authvane.core.service.AppResolverService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.AuthenticatedClient;
import com.authvane.core.service.ClientAuthenticatorService;
import com.authvane.core.service.IssuedAccessToken;
import com.authvane.core.service.LoginLockoutService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.RefreshTokenService;
import com.authvane.core.service.RotationResult;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.service.SessionSubject;
import java.nio.charset.StandardCharsets;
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
    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureTokenService secureTokenService;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordService passwordService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final AuditEventService auditEventService;
    private final LoginLockoutService loginLockoutService;
    private final UserSessionIssuanceSupport userSessionIssuanceSupport;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public TokenResponse login(
            String appSlug,
            PasswordGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {

        String ipKey = clientIp != null ? clientIp : "unknown";

        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.clientId(), authorizationHeader, originHeader);

        String normalizedEmail =
                request.email() != null ? request.email().trim().toLowerCase() : "";

        Optional<User> userOpt = userRepository.findByAppIdAndEmail(app.getId(), normalizedEmail);
        if (userOpt.isPresent() && loginLockoutService.isLocked(userOpt.get().getLockedUntil())) {
            passwordService.matchesOrDummy(request.password(), null);
            auditEventService.recordInNewTransaction(
                    app.getId(),
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.USER,
                    userOpt.get().getId(),
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        String storedHash = userOpt.map(User::getPasswordHash).orElse(null);
        boolean passwordMatches = passwordService.matchesOrDummy(request.password(), storedHash);

        if (!passwordMatches || userOpt.isEmpty()) {
            if (userOpt.isPresent()) {
                loginLockoutService.recordUserFailure(
                        app.getId(), userOpt.get().getId(), normalizedEmail, ipKey);
            }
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

        if (loginLockoutService.isLocked(user.getLockedUntil())) {
            auditEventService.recordInNewTransaction(
                    app.getId(),
                    null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.USER,
                    user.getId(),
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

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

        loginLockoutService.recordUserSuccess(user);

        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        TokenResponse response =
                userSessionIssuanceSupport
                        .issueSession(
                                user,
                                app,
                                clientEntity,
                                null,
                                "PASSWORD",
                                Map.of("email", normalizedEmail, "ip", ipKey))
                        .tokenResponse();

        log.info("User id={} successfully logged in to app slug={}", user.getId(), appSlug);

        return response;
    }

    @Transactional(readOnly = true)
    public TokenResponse refresh(
            String appSlug,
            RefreshTokenGrantRequest request,
            String authorizationHeader,
            String originHeader) {

        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.clientId(), authorizationHeader, originHeader);

        RotationResult rotationResult =
                refreshTokenService.rotate(
                        request.refreshToken(), authClient.clientId(), app.getId());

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
    public LogoutResponse logout(
            String appSlug,
            AppLogoutRequest request,
            String authorizationHeader,
            String originHeader) {

        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.clientId(), authorizationHeader, originHeader);

        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        String postLogoutRedirectUri = request.postLogoutRedirectUri();
        if (postLogoutRedirectUri != null && !postLogoutRedirectUri.isBlank()) {
            if (clientEntity.getAllowedRedirectUris() == null
                    || !clientEntity.getAllowedRedirectUris().contains(postLogoutRedirectUri)) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED, "Invalid postLogoutRedirectUri");
            }
        }

        String providerLogoutUrl =
                resolveProviderLogoutUrl(
                        app.getId(), request.refreshToken(), postLogoutRedirectUri);

        refreshTokenService.revokeSession(
                request.refreshToken(), RevocationReason.LOGOUT, app.getId());

        return new LogoutResponse(providerLogoutUrl);
    }

    private String resolveProviderLogoutUrl(
            UUID appId, String rawRefreshToken, String postLogoutRedirectUri) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return null;
        }
        String tokenHash = secureTokenService.sha256Hex(rawRefreshToken.trim());
        Optional<RefreshToken> tokenOpt =
                refreshTokenRepository
                        .findByTokenHash(tokenHash)
                        .filter(
                                token ->
                                        token.getUser() != null
                                                && token.getApp() != null
                                                && token.getApp().getId().equals(appId));
        if (tokenOpt.isEmpty()) {
            return null;
        }
        IdentityProvider provider = tokenOpt.get().getIdentityProvider();
        if (provider == null
                || provider.getEndSessionEndpoint() == null
                || provider.getEndSessionEndpoint().isBlank()) {
            return null;
        }
        org.springframework.web.util.UriComponentsBuilder builder =
                org.springframework.web.util.UriComponentsBuilder.fromUriString(
                                provider.getEndSessionEndpoint())
                        .queryParam("client_id", provider.getClientId());
        if (postLogoutRedirectUri != null && !postLogoutRedirectUri.isBlank()) {
            builder.queryParam("post_logout_redirect_uri", postLogoutRedirectUri);
        }
        return builder.encode(StandardCharsets.UTF_8).build().toUriString();
    }
}
