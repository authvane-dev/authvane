package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.AuthorizationCodeGrantRequest;
import com.authvane.core.dto.IdentityProviderSummaryResponse;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.service.AppResolverService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.AuthenticatedClient;
import com.authvane.core.service.ClientAuthenticatorService;
import com.authvane.core.service.ExternalIdentity;
import com.authvane.core.service.FederatedAccountResolver;
import com.authvane.core.service.FederatedIdentityVerificationException;
import com.authvane.core.service.FederatedIdentityVerifier;
import com.authvane.core.service.FederatedLoginService;
import com.authvane.core.service.IdentityProviderCommunicationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.MfaChallengeService;
import com.authvane.core.service.MfaFirstFactorContext;
import com.authvane.core.service.MfaOutcome;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.MfaPolicyService;
import com.authvane.core.service.OidcScope;
import com.authvane.core.service.OidcSession;
import com.authvane.core.service.ScopeParser;
import com.authvane.core.service.SecureTokenService;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Slf4j
@Service
@RequiredArgsConstructor
public class FederatedLoginServiceImpl implements FederatedLoginService {

    private static final long ATTEMPT_TTL_SECONDS = 600L;
    private static final long EXCHANGE_CODE_TTL_SECONDS = 60L;
    private static final String DEFAULT_SCOPES = "openid email profile";

    private final AppResolverService appResolver;
    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final IdentityProviderRepository identityProviderRepository;
    private final FederatedLoginAttemptRepository attemptRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ClientAuthenticatorService clientAuthenticator;
    private final UserSessionIssuanceSupport userSessionIssuanceSupport;
    private final ScopeParser scopeParser;
    private final SecureTokenService secureTokenService;
    private final KeyEncryptionService keyEncryptionService;
    private final IdentityProviderHttpClient identityProviderHttpClient;
    private final FederatedIdentityVerifier federatedIdentityVerifier;
    private final FederatedAccountResolver federatedAccountResolver;
    private final AuditEventService auditEventService;
    private final MfaPolicyService mfaPolicyService;
    private final MfaChallengeService mfaChallengeService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<IdentityProviderSummaryResponse> listEnabledProviders(
            String appSlug, String clientId) {
        App app = appResolver.requireActiveBySlug(appSlug);
        if (clientId == null || clientId.isBlank()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Client not found");
        }
        clientRepository
                .findByAppIdAndClientId(app.getId(), clientId)
                .filter(c -> c.getStatus() == ClientStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Client not found"));

        return identityProviderRepository
                .findAllByAppIdAndEnabledTrueOrderByCreatedAtAsc(app.getId())
                .stream()
                .map(
                        p ->
                                new IdentityProviderSummaryResponse(
                                        p.getAlias(), p.getDisplayName(), p.getProviderType()))
                .toList();
    }

    @Override
    @Transactional
    public URI authorize(
            String appSlug,
            String providerAlias,
            String clientId,
            String redirectUri,
            String codeChallenge,
            String codeChallengeMethod,
            String state,
            String tenantSlug) {
        App app =
                appRepository
                        .findBySlug(appSlug)
                        .filter(a -> a.getStatus() == AppStatus.ACTIVE)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.VALIDATION_FAILED,
                                                "Invalid application"));

        if (clientId == null || clientId.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Invalid client");
        }
        Client client =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), clientId)
                        .filter(c -> c.getStatus() == ClientStatus.ACTIVE)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.VALIDATION_FAILED, "Invalid client"));

        if (redirectUri == null
                || redirectUri.isBlank()
                || client.getAllowedRedirectUris() == null
                || !client.getAllowedRedirectUris().contains(redirectUri)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Invalid redirect_uri");
        }

        if (state == null || state.isBlank() || state.length() > 512) {
            return buildClientErrorRedirect(redirectUri, "invalid_request", null);
        }

        if (tenantSlug != null && tenantSlug.length() > 100) {
            return buildClientErrorRedirect(redirectUri, "invalid_request", state);
        }

        IdentityProvider provider =
                identityProviderRepository
                        .findByAppIdAndAlias(app.getId(), providerAlias)
                        .filter(IdentityProvider::isEnabled)
                        .orElse(null);
        if (provider == null) {
            return buildClientErrorRedirect(redirectUri, "invalid_request", state);
        }

        if (codeChallenge == null
                || codeChallenge.isBlank()
                || codeChallenge.length() > 255
                || !"S256".equals(codeChallengeMethod)) {
            return buildClientErrorRedirect(redirectUri, "invalid_request", state);
        }

        String internalState = secureTokenService.generate256BitToken();
        String stateHash = secureTokenService.sha256Hex(internalState);
        String nonce = secureTokenService.generate256BitToken();
        String providerCodeVerifier = secureTokenService.generate256BitToken();
        String associatedData = "federated-attempt:" + app.getId() + ":" + provider.getId();
        String verifierEncrypted =
                keyEncryptionService.encrypt(
                        providerCodeVerifier.getBytes(StandardCharsets.UTF_8), associatedData);
        String providerChallenge = sha256Base64Url(providerCodeVerifier);

        FederatedLoginAttempt attempt =
                FederatedLoginAttempt.builder()
                        .app(app)
                        .identityProvider(provider)
                        .client(client)
                        .stateHash(stateHash)
                        .providerNonce(nonce)
                        .providerCodeVerifierEncrypted(verifierEncrypted)
                        .clientRedirectUri(redirectUri)
                        .clientState(state)
                        .clientCodeChallenge(codeChallenge)
                        .tenantSlug(
                                tenantSlug != null && !tenantSlug.isBlank()
                                        ? tenantSlug.trim()
                                        : null)
                        .status(FederatedLoginAttemptStatus.PENDING)
                        .expiresAt(clock.instant().plusSeconds(ATTEMPT_TTL_SECONDS))
                        .build();
        attemptRepository.save(attempt);

        String callbackUrl = buildCallbackUrl(appSlug, provider.getAlias());
        String scopes =
                provider.getScopes() != null && !provider.getScopes().isBlank()
                        ? provider.getScopes().trim()
                        : DEFAULT_SCOPES;

        return UriComponentsBuilder.fromUriString(provider.getAuthorizationEndpoint())
                .queryParam("response_type", "code")
                .queryParam("client_id", provider.getClientId())
                .queryParam("redirect_uri", callbackUrl)
                .queryParam("scope", scopes)
                .queryParam("state", internalState)
                .queryParam("nonce", nonce)
                .queryParam("code_challenge", providerChallenge)
                .queryParam("code_challenge_method", "S256")
                .encode(StandardCharsets.UTF_8)
                .build()
                .toUri();
    }

    @Override
    public URI callback(
            String appSlug,
            String providerAlias,
            String code,
            String state,
            String error,
            String errorDescription) {
        if (state == null || state.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Invalid callback state");
        }

        ClaimedAttempt claimed =
                transactionTemplate.execute(
                        status -> claimPendingAttempt(appSlug, providerAlias, state));
        if (claimed == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Invalid callback state");
        }

        if (error != null && !error.isBlank()) {
            String mapped = "access_denied".equals(error) ? "access_denied" : "provider_error";
            recordFailure(claimed, mapped);
            return buildClientErrorRedirect(
                    claimed.clientRedirectUri(), mapped, claimed.clientState());
        }

        if (code == null || code.isBlank()) {
            recordFailure(claimed, "provider_error");
            return buildClientErrorRedirect(
                    claimed.clientRedirectUri(), "provider_error", claimed.clientState());
        }

        ExternalIdentity identity;
        try {
            String callbackUrl = buildCallbackUrl(appSlug, claimed.providerAlias());
            String idToken =
                    identityProviderHttpClient.exchangeCode(
                            claimed.tokenEndpoint(),
                            code,
                            callbackUrl,
                            claimed.providerClientId(),
                            claimed.providerClientSecret(),
                            claimed.providerCodeVerifier());
            if (idToken == null || idToken.isBlank()) {
                throw new FederatedIdentityVerificationException(
                        FederatedIdentityVerificationException.INVALID_PROVIDER_RESPONSE,
                        "ID token missing from provider token response");
            }
            identity =
                    federatedIdentityVerifier.verifyIdToken(
                            idToken,
                            claimed.issuer(),
                            claimed.providerClientId(),
                            claimed.providerNonce(),
                            claimed.jwksUri(),
                            claimed.emailVerifiedClaim());
        } catch (IdentityProviderCommunicationException e) {
            log.warn(
                    "Federated provider communication failure for appSlug={}, providerAlias={}, reason={}",
                    appSlug,
                    providerAlias,
                    e.getMessage());
            recordFailure(claimed, "provider_error");
            return buildClientErrorRedirect(
                    claimed.clientRedirectUri(), "provider_error", claimed.clientState());
        } catch (FederatedIdentityVerificationException e) {
            log.warn(
                    "Federated ID token verification failed for appSlug={}, providerAlias={}, reason={}",
                    appSlug,
                    providerAlias,
                    e.getReason());
            recordFailure(claimed, e.getReason());
            return buildClientErrorRedirect(
                    claimed.clientRedirectUri(), e.getReason(), claimed.clientState());
        }

        String authvaneCode;
        try {
            authvaneCode =
                    transactionTemplate.execute(
                            status -> completeAuthenticatedAttempt(claimed, identity));
        } catch (ApiException e) {
            String errorCode = e.getErrorCode().getCode();
            log.info(
                    "Federated account resolution rejected sign-in for appSlug={}, providerAlias={}, error={}",
                    appSlug,
                    providerAlias,
                    errorCode);
            recordFailure(claimed, errorCode);
            return buildClientErrorRedirect(
                    claimed.clientRedirectUri(), errorCode, claimed.clientState());
        }

        return buildClientSuccessRedirect(
                claimed.clientRedirectUri(), authvaneCode, claimed.clientState());
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse exchangeAuthorizationCode(
            String appSlug,
            AuthorizationCodeGrantRequest request,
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

        Instant now = clock.instant();
        String codeHash = secureTokenService.sha256Hex(request.code().trim());
        FederatedLoginAttempt attempt =
                attemptRepository
                        .findByExchangeCodeHashForUpdate(codeHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT,
                                                "Invalid or expired authorization code"));

        if (!attempt.getApp().getId().equals(app.getId())) {
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Invalid or expired authorization code");
        }

        if (attempt.getStatus() == FederatedLoginAttemptStatus.EXCHANGED) {
            mfaChallengeService.consumeByFederatedLoginAttempt(attempt.getId());
            if (attempt.getRefreshTokenFamilyId() != null) {
                refreshTokenRepository.revokeByFamilyId(
                        attempt.getRefreshTokenFamilyId(), RevocationReason.REUSE_DETECTED, now);
                auditEventService.recordInNewTransaction(
                        app.getId(),
                        attempt.getUser() != null && attempt.getUser().getTenant() != null
                                ? attempt.getUser().getTenant().getId()
                                : null,
                        AuditEventType.REFRESH_TOKEN_REUSE_DETECTED,
                        AuditTargetType.SESSION,
                        attempt.getRefreshTokenFamilyId(),
                        Map.of("reason", "AUTHORIZATION_CODE_REUSE"));
            }
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Authorization code has already been used");
        }

        if (attempt.getStatus() != FederatedLoginAttemptStatus.AUTHENTICATED
                || attempt.getExchangeExpiresAt() == null
                || !attempt.getExchangeExpiresAt().isAfter(now)) {
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Invalid or expired authorization code");
        }

        if (!attempt.getClient().getId().equals(authClient.id())
                || !attempt.getClientRedirectUri().equals(request.redirectUri())) {
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Invalid or expired authorization code");
        }

        String computedChallenge = sha256Base64Url(request.codeVerifier());
        if (!MessageDigest.isEqual(
                computedChallenge.getBytes(StandardCharsets.US_ASCII),
                attempt.getClientCodeChallenge().getBytes(StandardCharsets.US_ASCII))) {
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Invalid or expired authorization code");
        }

        User user = attempt.getUser();
        if (user == null
                || user.getStatus() != UserStatus.ACTIVE
                || user.getTenant() == null
                || user.getTenant().getStatus() != TenantStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_GRANT, "Account cannot sign in");
        }

        Client clientEntity =
                clientRepository
                        .findById(authClient.id())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_CLIENT, "Client not found"));

        IdentityProvider provider = attempt.getIdentityProvider();
        MfaOutcome mfaOutcome =
                mfaPolicyService.evaluateAfterFirstFactor(
                        new MfaOwner.UserOwner(app.getId(), user.getId()),
                        MfaFirstFactorContext.appFederated(
                                app,
                                clientEntity,
                                provider,
                                attempt,
                                provider.getAlias(),
                                scopeParser.format(scopes),
                                nonce.orElse(null)));
        if (!(mfaOutcome instanceof MfaOutcome.IssueTokens)) {
            attempt.setStatus(FederatedLoginAttemptStatus.EXCHANGED);
            attemptRepository.save(attempt);
            throw mfaPolicyService.toChallengeException(mfaOutcome);
        }

        UserSessionIssuanceSupport.IssuedUserSession issued =
                userSessionIssuanceSupport.issueSession(
                        user,
                        app,
                        clientEntity,
                        provider.getId(),
                        provider.getAlias(),
                        Map.of("ip", ipKey),
                        new OidcSession(scopes, nonce, now));

        attempt.setRefreshTokenFamilyId(issued.familyId());
        attempt.setStatus(FederatedLoginAttemptStatus.EXCHANGED);
        attemptRepository.save(attempt);

        return issued.tokenResponse();
    }

    private ClaimedAttempt claimPendingAttempt(
            String appSlug, String providerAlias, String rawState) {
        String stateHash = secureTokenService.sha256Hex(rawState);
        FederatedLoginAttempt attempt =
                attemptRepository
                        .findWithDetailsByStateHash(stateHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.VALIDATION_FAILED,
                                                "Invalid callback state"));

        App app = attempt.getApp();
        IdentityProvider provider = attempt.getIdentityProvider();
        Instant now = clock.instant();

        if (!app.getSlug().equals(appSlug)
                || app.getStatus() != AppStatus.ACTIVE
                || !provider.getAlias().equals(providerAlias)
                || !attempt.getExpiresAt().isAfter(now)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Invalid or expired attempt");
        }

        int updated =
                attemptRepository.transitionStatusIfExpectedAndNotExpired(
                        attempt.getId(),
                        FederatedLoginAttemptStatus.PENDING,
                        FederatedLoginAttemptStatus.CALLBACK_RECEIVED,
                        now);
        if (updated == 0) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Login attempt is no longer pending");
        }

        String clientSecret = null;
        if (provider.getClientSecretEncrypted() != null
                && !provider.getClientSecretEncrypted().isBlank()) {
            byte[] secretBytes =
                    keyEncryptionService.decrypt(
                            provider.getClientSecretEncrypted(),
                            "identity-provider:" + app.getId() + ":" + provider.getAlias());
            clientSecret = new String(secretBytes, StandardCharsets.UTF_8);
        }

        byte[] verifierBytes =
                keyEncryptionService.decrypt(
                        attempt.getProviderCodeVerifierEncrypted(),
                        "federated-attempt:" + app.getId() + ":" + provider.getId());
        String codeVerifier = new String(verifierBytes, StandardCharsets.UTF_8);

        return new ClaimedAttempt(
                attempt.getId(),
                app.getId(),
                provider.getId(),
                provider.getAlias(),
                provider.getIssuer(),
                provider.getTokenEndpoint(),
                provider.getJwksUri(),
                provider.getClientId(),
                clientSecret,
                provider.getEmailVerifiedClaim(),
                attempt.getProviderNonce(),
                codeVerifier,
                attempt.getClientRedirectUri(),
                attempt.getClientState(),
                attempt.getTenantSlug());
    }

    private String completeAuthenticatedAttempt(ClaimedAttempt claimed, ExternalIdentity identity) {
        App app =
                appRepository
                        .findById(claimed.appId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Application not found"));
        IdentityProvider provider =
                identityProviderRepository
                        .findById(claimed.providerId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Identity provider not found"));
        FederatedLoginAttempt attempt =
                attemptRepository
                        .findById(claimed.attemptId())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.VALIDATION_FAILED,
                                                "Login attempt not found"));

        User user =
                federatedAccountResolver.resolveOrCreateUser(
                        app, provider, identity, claimed.tenantSlug());

        String exchangeCode = secureTokenService.generate256BitToken();
        attempt.setUser(user);
        attempt.setExchangeCodeHash(secureTokenService.sha256Hex(exchangeCode));
        attempt.setExchangeExpiresAt(clock.instant().plusSeconds(EXCHANGE_CODE_TTL_SECONDS));
        attempt.setStatus(FederatedLoginAttemptStatus.AUTHENTICATED);
        attemptRepository.save(attempt);
        return exchangeCode;
    }

    private void recordFailure(ClaimedAttempt claimed, String errorCode) {
        transactionTemplate.executeWithoutResult(
                status ->
                        attemptRepository
                                .findById(claimed.attemptId())
                                .ifPresent(
                                        attempt -> {
                                            attempt.setStatus(FederatedLoginAttemptStatus.FAILED);
                                            attemptRepository.save(attempt);
                                        }));
        auditEventService.recordInNewTransaction(
                claimed.appId(),
                null,
                AuditEventType.FEDERATED_LOGIN_FAILED,
                AuditTargetType.IDENTITY_PROVIDER,
                claimed.providerId(),
                Map.of("providerAlias", claimed.providerAlias(), "error", errorCode));
    }

    private URI buildClientSuccessRedirect(String redirectUri, String code, String state) {
        UriComponentsBuilder builder =
                UriComponentsBuilder.fromUriString(redirectUri).queryParam("code", code);
        if (state != null && !state.isBlank()) {
            builder.queryParam("state", state);
        }
        return builder.encode(StandardCharsets.UTF_8).build().toUri();
    }

    private URI buildClientErrorRedirect(String redirectUri, String error, String state) {
        UriComponentsBuilder builder =
                UriComponentsBuilder.fromUriString(redirectUri).queryParam("error", error);
        if (state != null && !state.isBlank()) {
            builder.queryParam("state", state);
        }
        return builder.encode(StandardCharsets.UTF_8).build().toUri();
    }

    private String buildCallbackUrl(String appSlug, String providerAlias) {
        String baseUrl = authvaneProperties.getPublicBaseUrl();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/v1/" + appSlug + "/auth/federated/" + providerAlias + "/callback";
    }

    private static String sha256Base64Url(String verifier) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private record ClaimedAttempt(
            UUID attemptId,
            UUID appId,
            UUID providerId,
            String providerAlias,
            String issuer,
            String tokenEndpoint,
            String jwksUri,
            String providerClientId,
            String providerClientSecret,
            String emailVerifiedClaim,
            String providerNonce,
            String providerCodeVerifier,
            String clientRedirectUri,
            String clientState,
            String tenantSlug) {}
}
