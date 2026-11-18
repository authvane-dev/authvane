package com.company.uaa.service.auth.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppResolverService;
import com.company.uaa.service.auth.AppLoginService;
import com.company.uaa.service.client.AuthenticatedClient;
import com.company.uaa.service.client.ClientAuthenticatorService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.RotationResult;
import com.company.uaa.service.token.SessionSubject;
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
    private final UaaProperties uaaProperties;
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
                uaaProperties.getTokens().getRefreshTokenTtl().toSeconds());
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
