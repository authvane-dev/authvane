package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.IdentityProviderSummaryResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.service.AppResolverService;
import com.authvane.core.service.FederatedLoginService;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.SecureTokenService;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
public class FederatedLoginServiceImpl implements FederatedLoginService {

    private static final long ATTEMPT_TTL_SECONDS = 600L;
    private static final String DEFAULT_SCOPES = "openid email profile";

    private final AppResolverService appResolver;
    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final IdentityProviderRepository identityProviderRepository;
    private final FederatedLoginAttemptRepository attemptRepository;
    private final SecureTokenService secureTokenService;
    private final KeyEncryptionService keyEncryptionService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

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
}
