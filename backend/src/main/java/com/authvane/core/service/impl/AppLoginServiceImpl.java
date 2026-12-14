package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AppLogoutRequest;
import com.authvane.core.dto.AppMfaSetupRequest;
import com.authvane.core.dto.LogoutResponse;
import com.authvane.core.dto.MfaOtpGrantRequest;
import com.authvane.core.dto.MfaRecoveryCodeGrantRequest;
import com.authvane.core.dto.MfaSetupResponse;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.RefreshTokenGrantRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.Client;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.MfaChallenge;
import com.authvane.core.model.MfaChallengePurpose;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.RefreshToken;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppLoginService;
import com.authvane.core.service.AppResolverService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.AuthenticatedClient;
import com.authvane.core.service.ClientAuthenticatorService;
import com.authvane.core.service.IdTokenIssuerService;
import com.authvane.core.service.IssuedAccessToken;
import com.authvane.core.service.LoginLockoutService;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailService;
import com.authvane.core.service.MfaChallengeService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaFirstFactorContext;
import com.authvane.core.service.MfaOutcome;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.MfaPolicyService;
import com.authvane.core.service.OidcScope;
import com.authvane.core.service.OidcSession;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.RefreshTokenService;
import com.authvane.core.service.RotationResult;
import com.authvane.core.service.ScopeParser;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.service.SessionSubject;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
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
public class AppLoginServiceImpl implements AppLoginService {

    private final AppResolverService appResolver;
    private final ClientAuthenticatorService clientAuthenticator;
    private final ClientRepository clientRepository;
    private final FederatedLoginAttemptRepository federatedLoginAttemptRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureTokenService secureTokenService;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordService passwordService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final AuditEventService auditEventService;
    private final LoginLockoutService loginLockoutService;
    private final MfaPolicyService mfaPolicyService;
    private final MfaChallengeService mfaChallengeService;
    private final MfaFactorService mfaFactorService;
    private final MailService mailService;
    private final UserSessionIssuanceSupport userSessionIssuanceSupport;
    private final ScopeParser scopeParser;
    private final IdTokenIssuerService idTokenIssuerService;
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

        java.util.Set<OidcScope> scopes = scopeParser.parse(request.scope());
        Optional<String> nonce = Optional.ofNullable(request.nonce()).filter(n -> !n.isBlank());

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
                                ipKey,
                                scopes,
                                nonce));
    }

    private TokenResponse startUserSession(
            String appSlug,
            App app,
            AuthenticatedClient authClient,
            UUID userId,
            String verifiedHash,
            String normalizedEmail,
            String ipKey,
            java.util.Set<OidcScope> scopes,
            Optional<String> nonce) {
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

        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        MfaOutcome outcome =
                mfaPolicyService.evaluateAfterFirstFactor(
                        new MfaOwner.UserOwner(app.getId(), user.getId()),
                        MfaFirstFactorContext.appPassword(
                                app, clientEntity, scopeParser.format(scopes), nonce.orElse(null)));
        if (!(outcome instanceof MfaOutcome.IssueTokens)) {
            throw mfaPolicyService.toChallengeException(outcome);
        }

        loginLockoutService.recordUserSuccess(user);

        TokenResponse response =
                userSessionIssuanceSupport
                        .issueSession(
                                user,
                                app,
                                clientEntity,
                                null,
                                "PASSWORD",
                                Map.of("email", normalizedEmail, "ip", ipKey),
                                new OidcSession(scopes, nonce, clock.instant()))
                        .tokenResponse();

        log.info("User id={} successfully logged in to app slug={}", user.getId(), appSlug);

        return response;
    }

    @Override
    public MfaSetupResponse setupAppMfa(
            String appSlug,
            AppMfaSetupRequest request,
            String authorizationHeader,
            String originHeader) {
        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), request.clientId(), authorizationHeader, originHeader);

        MfaChallenge challenge =
                mfaChallengeService.requireValidAppChallenge(
                        request.mfaToken(),
                        app.getId(),
                        authClient.id(),
                        MfaChallengePurpose.ENROLL);
        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), challenge.getUser().getId());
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
    public TokenResponse verifyMfaOtp(
            String appSlug,
            MfaOtpGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {
        return verifyAppMfa(
                appSlug,
                request.clientId(),
                request.mfaToken(),
                request.code(),
                null,
                authorizationHeader,
                originHeader,
                clientIp);
    }

    @Override
    public TokenResponse verifyMfaRecoveryCode(
            String appSlug,
            MfaRecoveryCodeGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {
        return verifyAppMfa(
                appSlug,
                request.clientId(),
                request.mfaToken(),
                null,
                request.recoveryCode(),
                authorizationHeader,
                originHeader,
                clientIp);
    }

    private TokenResponse verifyAppMfa(
            String appSlug,
            String clientId,
            String mfaToken,
            String code,
            String recoveryCode,
            String authorizationHeader,
            String originHeader,
            String clientIp) {
        String ipKey = clientIp != null ? clientIp : "unknown";
        App app = appResolver.requireActiveBySlug(appSlug);
        AuthenticatedClient authClient =
                clientAuthenticator.authenticate(
                        app.getId(), clientId, authorizationHeader, originHeader);

        MfaChallenge challenge =
                mfaChallengeService.requireValidAppChallenge(
                        mfaToken, app.getId(), authClient.id(), null);
        UUID challengeId = challenge.getId();
        UUID userId = challenge.getUser().getId();
        UUID identityProviderId =
                challenge.getIdentityProvider() != null
                        ? challenge.getIdentityProvider().getId()
                        : null;
        UUID federatedAttemptId =
                challenge.getFederatedLoginAttempt() != null
                        ? challenge.getFederatedLoginAttempt().getId()
                        : null;
        String loginMethod = challenge.getLoginMethod();
        MfaChallengePurpose purpose = challenge.getPurpose();
        String challengeScope = challenge.getScope();
        String challengeNonce = challenge.getNonce();

        User user =
                userRepository
                        .findByIdWithAppAndTenant(userId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT,
                                                "Invalid or expired MFA token"));
        String normalizedEmail = user.getEmail().toLowerCase();

        if (loginLockoutService.isLocked(user.getLockedUntil())) {
            mfaChallengeService.consumeInNewTransaction(challengeId);
            auditEventService.recordInNewTransaction(
                    app.getId(),
                    user.getTenant() != null ? user.getTenant().getId() : null,
                    AuditEventType.LOGIN_FAILED,
                    AuditTargetType.USER,
                    userId,
                    Map.of("email", normalizedEmail, "ip", ipKey, "reason", "ACCOUNT_LOCKED"));
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        if (user.getStatus() == UserStatus.DISABLED
                || (user.getTenant() != null
                        && user.getTenant().getStatus() == TenantStatus.INACTIVE)) {
            mfaChallengeService.consumeInNewTransaction(challengeId);
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Account or tenant is disabled");
        }

        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), userId);

        if (purpose == MfaChallengePurpose.ENROLL) {
            if (recoveryCode != null) {
                throw new ApiException(
                        ErrorCode.INVALID_MFA_CODE, "Recovery code cannot be used to finish setup");
            }
            List<String> recoveryCodes;
            try {
                recoveryCodes = mfaFactorService.confirm(owner, code);
            } catch (ApiException ex) {
                if (ex.getErrorCode() == ErrorCode.INVALID_MFA_CODE) {
                    handleAppMfaFailure(app, user, challengeId, normalizedEmail, ipKey);
                }
                throw ex;
            }
            return completeAppMfaSession(
                    app,
                    authClient.id(),
                    userId,
                    challengeId,
                    identityProviderId,
                    federatedAttemptId,
                    loginMethod,
                    normalizedEmail,
                    ipKey,
                    "TOTP",
                    recoveryCodes,
                    null,
                    challengeScope,
                    challengeNonce);
        }

        if (code != null) {
            boolean verified = mfaFactorService.verifyTotp(owner, code);
            if (!verified) {
                handleAppMfaFailure(app, user, challengeId, normalizedEmail, ipKey);
                throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid verification code");
            }
            return completeAppMfaSession(
                    app,
                    authClient.id(),
                    userId,
                    challengeId,
                    identityProviderId,
                    federatedAttemptId,
                    loginMethod,
                    normalizedEmail,
                    ipKey,
                    "TOTP",
                    null,
                    null,
                    challengeScope,
                    challengeNonce);
        }

        OptionalInt remaining = mfaFactorService.verifyAndConsumeRecoveryCode(owner, recoveryCode);
        if (remaining.isEmpty()) {
            handleAppMfaFailure(app, user, challengeId, normalizedEmail, ipKey);
            throw new ApiException(ErrorCode.INVALID_MFA_CODE, "Invalid recovery code");
        }

        return completeAppMfaSession(
                app,
                authClient.id(),
                userId,
                challengeId,
                identityProviderId,
                federatedAttemptId,
                loginMethod,
                normalizedEmail,
                ipKey,
                "RECOVERY_CODE",
                null,
                remaining.getAsInt(),
                challengeScope,
                challengeNonce);
    }

    private TokenResponse completeAppMfaSession(
            App app,
            UUID clientUuid,
            UUID userId,
            UUID challengeId,
            UUID identityProviderId,
            UUID federatedAttemptId,
            String loginMethod,
            String normalizedEmail,
            String ipKey,
            String mfaMethod,
            List<String> mfaRecoveryCodes,
            Integer remainingRecoveryCodes,
            String challengeScope,
            String challengeNonce) {
        return transactionTemplate.execute(
                status -> {
                    mfaChallengeService.consume(challengeId);
                    User freshUser = userRepository.findByIdWithAppAndTenant(userId).orElseThrow();
                    Client clientEntity =
                            clientRepository
                                    .findById(clientUuid)
                                    .orElseThrow(
                                            () ->
                                                    new ApiException(
                                                            ErrorCode.INVALID_CLIENT,
                                                            "Client not found"));

                    if (remainingRecoveryCodes != null) {
                        auditEventService.record(
                                app.getId(),
                                freshUser.getTenant().getId(),
                                AuditEventType.MFA_RECOVERY_CODE_USED,
                                AuditTargetType.USER,
                                userId,
                                Map.of("remaining", remainingRecoveryCodes));
                        sendAppRecoveryCodeUsedEmail(app, freshUser, remainingRecoveryCodes);
                    }

                    loginLockoutService.recordUserSuccess(freshUser);

                    java.util.Set<OidcScope> oidcScopes = scopeParser.parse(challengeScope);
                    Optional<String> oidcNonce =
                            Optional.ofNullable(challengeNonce).filter(n -> !n.isBlank());

                    UserSessionIssuanceSupport.IssuedUserSession issued =
                            userSessionIssuanceSupport.issueSession(
                                    freshUser,
                                    app,
                                    clientEntity,
                                    identityProviderId,
                                    loginMethod,
                                    Map.of(
                                            "email", normalizedEmail,
                                            "ip", ipKey,
                                            "mfa", mfaMethod),
                                    new OidcSession(oidcScopes, oidcNonce, clock.instant()));

                    if (federatedAttemptId != null) {
                        federatedLoginAttemptRepository
                                .findById(federatedAttemptId)
                                .ifPresent(
                                        attempt -> {
                                            attempt.setRefreshTokenFamilyId(issued.familyId());
                                            federatedLoginAttemptRepository.saveAndFlush(attempt);
                                        });
                    }

                    TokenResponse response = issued.tokenResponse();
                    response.setMfaRecoveryCodes(mfaRecoveryCodes);
                    return response;
                });
    }

    private void handleAppMfaFailure(
            App app, User user, UUID challengeId, String normalizedEmail, String ipKey) {
        mfaChallengeService.recordFailedAttemptInNewTransaction(challengeId);
        loginLockoutService.recordUserFailure(app.getId(), user.getId(), normalizedEmail, ipKey);
        userRepository
                .findById(user.getId())
                .ifPresent(
                        reloaded -> {
                            if (loginLockoutService.isLocked(reloaded.getLockedUntil())) {
                                mfaChallengeService.consumeInNewTransaction(challengeId);
                            }
                        });
        auditEventService.recordInNewTransaction(
                app.getId(),
                user.getTenant() != null ? user.getTenant().getId() : null,
                AuditEventType.LOGIN_FAILED,
                AuditTargetType.USER,
                user.getId(),
                Map.of("email", normalizedEmail, "ip", ipKey, "reason", "MFA_INVALID_CODE"));
    }

    private void sendAppRecoveryCodeUsedEmail(App app, User user, int remaining) {
        String firstName =
                user.getFirstName() != null && !user.getFirstName().isBlank()
                        ? user.getFirstName()
                        : "there";
        mailService.send(
                new MailMessage(
                        user.getEmail(),
                        app.getName(),
                        "Recovery code used on your account",
                        "app-mfa-recovery-code-used",
                        Map.of(
                                "firstName", firstName,
                                "appName", app.getName(),
                                "remaining", remaining)));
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

        String sessionScope = rotationResult.scope();
        java.util.Set<OidcScope> scopes = scopeParser.parse(sessionScope);

        IssuedAccessToken newAccessToken =
                accessTokenIssuer.issueForUser(
                        user, app, tenant, clientEntity, roleNames, sessionScope);

        String newIdToken =
                idTokenIssuerService
                        .issue(
                                user,
                                app,
                                clientEntity,
                                new OidcSession(
                                        scopes,
                                        Optional.empty(),
                                        rotationResult.sessionStartedAt()))
                        .orElse(null);

        long refreshExpiresIn =
                Math.max(
                        0,
                        Duration.between(clock.instant(), rotationResult.expiresAt()).toSeconds());

        return TokenResponse.builder()
                .accessToken(newAccessToken.tokenValue())
                .refreshToken(rotationResult.rawRefreshToken())
                .tokenType("Bearer")
                .expiresIn(newAccessToken.expiresInSeconds())
                .refreshExpiresIn(refreshExpiresIn)
                .idToken(newIdToken)
                .scope(sessionScope)
                .build();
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
