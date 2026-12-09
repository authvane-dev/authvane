package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.CreateIdentityProviderRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryRequest;
import com.authvane.core.dto.IdentityProviderDiscoveryResponse;
import com.authvane.core.dto.IdentityProviderResponse;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.ProviderUrlValidator;
import com.authvane.core.dto.UpdateIdentityProviderRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.UserIdentityRepository;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.IdentityProviderCommunicationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.IdentityProviderService;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.OidcDiscoveryDocument;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdentityProviderServiceImpl implements IdentityProviderService {

    private static final String DEFAULT_SCOPES = "openid email profile";
    private static final String DEFAULT_EMAIL_VERIFIED_CLAIM = "email_verified";
    private static final String WELL_KNOWN_SUFFIX = "/.well-known/openid-configuration";

    private final AppRepository appRepository;
    private final IdentityProviderRepository identityProviderRepository;
    private final UserIdentityRepository userIdentityRepository;
    private final KeyEncryptionService keyEncryptionService;
    private final AuditEventService auditEventService;
    private final AuthvaneProperties authvaneProperties;
    private final IdentityProviderHttpClient identityProviderHttpClient;

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<IdentityProviderResponse> listProviders(UUID appId, Pageable pageable) {
        App app = requireApp(appId);
        List<IdentityProvider> all =
                identityProviderRepository.findAllByAppIdOrderByCreatedAtAsc(appId);
        Map<UUID, Long> countsByProvider = new HashMap<>();
        for (Object[] row : userIdentityRepository.countByAppIdGroupedByProvider(appId)) {
            countsByProvider.put((UUID) row[0], (Long) row[1]);
        }

        int start = (int) Math.min(pageable.getOffset(), all.size());
        int end = Math.min(start + pageable.getPageSize(), all.size());
        List<IdentityProviderResponse> pageContent =
                all.subList(start, end).stream()
                        .map(
                                p ->
                                        toResponse(
                                                p,
                                                app.getSlug(),
                                                countsByProvider.getOrDefault(p.getId(), 0L)))
                        .toList();
        Page<IdentityProvider> page =
                new PageImpl<>(
                        all.subList(start, end), pageable, all.size());
        return PagedResponse.of(page, pageContent);
    }

    @Override
    @Transactional(readOnly = true)
    public IdentityProviderResponse getProvider(UUID appId, UUID providerId) {
        App app = requireApp(appId);
        IdentityProvider provider = requireProvider(appId, providerId);
        long linkedCount = userIdentityRepository.countByIdentityProviderId(provider.getId());
        return toResponse(provider, app.getSlug(), linkedCount);
    }

    @Override
    @Transactional
    public IdentityProviderResponse createProvider(
            UUID appId, UUID callerManagerId, CreateIdentityProviderRequest request) {
        App app = requireApp(appId);
        String alias = request.alias().trim().toLowerCase();

        if (identityProviderRepository.existsByAppIdAndAlias(appId, alias)) {
            throw new ApiException(
                    ErrorCode.SLUG_TAKEN,
                    "Identity provider alias already exists in this app: " + alias);
        }

        String scopes =
                hasText(request.scopes()) ? normalizeScopes(request.scopes()) : DEFAULT_SCOPES;
        validateScopesContainOpenId(scopes);

        String emailVerifiedClaim =
                hasText(request.emailVerifiedClaim())
                        ? request.emailVerifiedClaim().trim()
                        : DEFAULT_EMAIL_VERIFIED_CLAIM;

        boolean enabled = Boolean.TRUE.equals(request.enabled());
        String encryptedSecret = null;
        if (hasText(request.clientSecret())) {
            encryptedSecret = encryptSecret(appId, alias, request.clientSecret().trim());
        } else if (enabled) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "Client secret is required to enable an identity provider");
        }

        IdentityProvider provider =
                IdentityProvider.builder()
                        .app(app)
                        .alias(alias)
                        .displayName(request.displayName().trim())
                        .providerType(request.providerType())
                        .issuer(request.issuer().trim())
                        .authorizationEndpoint(request.authorizationEndpoint().trim())
                        .tokenEndpoint(request.tokenEndpoint().trim())
                        .jwksUri(request.jwksUri().trim())
                        .endSessionEndpoint(
                                hasText(request.endSessionEndpoint())
                                        ? request.endSessionEndpoint().trim()
                                        : null)
                        .clientId(request.clientId().trim())
                        .clientSecretEncrypted(encryptedSecret)
                        .scopes(scopes)
                        .emailVerifiedClaim(emailVerifiedClaim)
                        .enabled(enabled)
                        .build();

        IdentityProvider saved = identityProviderRepository.saveAndFlush(provider);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.IDENTITY_PROVIDER_CREATED,
                AuditTargetType.IDENTITY_PROVIDER,
                saved.getId(),
                Map.of(
                        "alias",
                        saved.getAlias(),
                        "providerType",
                        saved.getProviderType().name(),
                        "enabled",
                        saved.isEnabled()));

        return toResponse(saved, app.getSlug(), 0L);
    }

    @Override
    @Transactional
    public IdentityProviderResponse updateProvider(
            UUID appId,
            UUID callerManagerId,
            UUID providerId,
            UpdateIdentityProviderRequest request) {
        App app = requireApp(appId);
        IdentityProvider provider = requireProvider(appId, providerId);

        if (request.displayName() != null) {
            if (request.displayName().isBlank()) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED, "Display name must not be blank");
            }
            provider.setDisplayName(request.displayName().trim());
        }
        if (request.issuer() != null) {
            provider.setIssuer(requireValidUrl(request.issuer(), "issuer"));
        }
        if (request.authorizationEndpoint() != null) {
            provider.setAuthorizationEndpoint(
                    requireValidUrl(request.authorizationEndpoint(), "authorizationEndpoint"));
        }
        if (request.tokenEndpoint() != null) {
            provider.setTokenEndpoint(
                    requireValidUrl(request.tokenEndpoint(), "tokenEndpoint"));
        }
        if (request.jwksUri() != null) {
            provider.setJwksUri(requireValidUrl(request.jwksUri(), "jwksUri"));
        }
        if (request.endSessionEndpoint() != null) {
            if (request.endSessionEndpoint().isBlank()) {
                provider.setEndSessionEndpoint(null);
            } else {
                provider.setEndSessionEndpoint(
                        requireValidUrl(request.endSessionEndpoint(), "endSessionEndpoint"));
            }
        }
        if (request.clientId() != null) {
            if (request.clientId().isBlank()) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED, "Client ID must not be blank");
            }
            provider.setClientId(request.clientId().trim());
        }
        if (hasText(request.clientSecret())) {
            provider.setClientSecretEncrypted(
                    encryptSecret(appId, provider.getAlias(), request.clientSecret().trim()));
        }
        if (request.scopes() != null) {
            String scopes = normalizeScopes(request.scopes());
            validateScopesContainOpenId(scopes);
            provider.setScopes(scopes);
        }
        if (request.emailVerifiedClaim() != null) {
            if (request.emailVerifiedClaim().isBlank()) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED, "Email verified claim must not be blank");
            }
            provider.setEmailVerifiedClaim(request.emailVerifiedClaim().trim());
        }
        if (request.enabled() != null) {
            if (request.enabled() && !hasText(provider.getClientSecretEncrypted())) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED,
                        "Client secret is required to enable an identity provider");
            }
            provider.setEnabled(request.enabled());
        }

        IdentityProvider saved = identityProviderRepository.saveAndFlush(provider);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.IDENTITY_PROVIDER_UPDATED,
                AuditTargetType.IDENTITY_PROVIDER,
                saved.getId(),
                Map.of("alias", saved.getAlias(), "enabled", saved.isEnabled()));

        long linkedCount = userIdentityRepository.countByIdentityProviderId(saved.getId());
        return toResponse(saved, app.getSlug(), linkedCount);
    }

    @Override
    @Transactional
    public void deleteProvider(UUID appId, UUID callerManagerId, UUID providerId) {
        requireApp(appId);
        IdentityProvider provider = requireProvider(appId, providerId);

        long linkedUsers = userIdentityRepository.countByIdentityProviderId(providerId);
        if (linkedUsers > 0) {
            throw new ApiException(
                    ErrorCode.IDENTITY_PROVIDER_IN_USE,
                    "Cannot delete identity provider with linked users; disable it instead");
        }

        String alias = provider.getAlias();
        identityProviderRepository.delete(provider);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.IDENTITY_PROVIDER_DELETED,
                AuditTargetType.IDENTITY_PROVIDER,
                providerId,
                Map.of("alias", alias));
    }

    @Override
    @Transactional(readOnly = true)
    public IdentityProviderDiscoveryResponse discover(
            UUID appId, IdentityProviderDiscoveryRequest request) {
        requireApp(appId);
        String input = request.issuer().trim();
        if (!ProviderUrlValidator.isValidProviderUrl(input, false)) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Issuer must be a valid HTTPS URL");
        }

        String normalizedIssuer =
                input.endsWith(WELL_KNOWN_SUFFIX)
                        ? input.substring(0, input.length() - WELL_KNOWN_SUFFIX.length())
                        : input;
        String base =
                normalizedIssuer.endsWith("/")
                        ? normalizedIssuer.substring(0, normalizedIssuer.length() - 1)
                        : normalizedIssuer;
        String discoveryUrl = base + WELL_KNOWN_SUFFIX;

        OidcDiscoveryDocument doc;
        try {
            doc = identityProviderHttpClient.fetchDiscovery(discoveryUrl);
        } catch (IdentityProviderCommunicationException ex) {
            log.warn(
                    "OIDC discovery failed for discoveryUrl={}, reason={}",
                    discoveryUrl,
                    ex.getMessage());
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Could not load the discovery document");
        }

        if (!normalizedIssuer.equals(doc.issuer())) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED,
                    "Discovery document issuer does not match the requested issuer");
        }

        return new IdentityProviderDiscoveryResponse(
                doc.issuer(),
                doc.authorizationEndpoint(),
                doc.tokenEndpoint(),
                doc.jwksUri(),
                doc.endSessionEndpoint());
    }

    private App requireApp(UUID appId) {
        return appRepository
                .findById(appId)
                .orElseThrow(
                        () ->
                                new ApiException(
                                        ErrorCode.NOT_FOUND, "Application not found: " + appId));
    }

    private IdentityProvider requireProvider(UUID appId, UUID providerId) {
        return identityProviderRepository
                .findByIdAndAppId(providerId, appId)
                .orElseThrow(
                        () ->
                                new ApiException(
                                        ErrorCode.NOT_FOUND,
                                        "Identity provider not found: " + providerId));
    }

    private String encryptSecret(UUID appId, String alias, String rawSecret) {
        return keyEncryptionService.encrypt(
                rawSecret.getBytes(StandardCharsets.UTF_8),
                "identity-provider:" + appId + ":" + alias);
    }

    private static String normalizeScopes(String scopes) {
        return String.join(
                " ",
                Arrays.stream(scopes.trim().split("\\s+"))
                        .filter(s -> !s.isEmpty())
                        .toList());
    }

    private static void validateScopesContainOpenId(String scopes) {
        boolean hasOpenId =
                Arrays.stream(scopes.split("\\s+")).anyMatch("openid"::equals);
        if (!hasOpenId) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Scopes must include 'openid'");
        }
    }

    private static String requireValidUrl(String raw, String fieldName) {
        if (!ProviderUrlValidator.isValidProviderUrl(raw, true)) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Invalid HTTPS URL for " + fieldName);
        }
        return raw.trim();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private IdentityProviderResponse toResponse(
            IdentityProvider provider, String appSlug, long linkedUserCount) {
        String baseUrl = authvaneProperties.getPublicBaseUrl();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String callbackUrl =
                baseUrl + "/v1/" + appSlug + "/auth/federated/" + provider.getAlias() + "/callback";
        return new IdentityProviderResponse(
                provider.getId(),
                provider.getApp().getId(),
                provider.getAlias(),
                provider.getDisplayName(),
                provider.getProviderType(),
                provider.getIssuer(),
                provider.getAuthorizationEndpoint(),
                provider.getTokenEndpoint(),
                provider.getJwksUri(),
                provider.getEndSessionEndpoint(),
                provider.getClientId(),
                hasText(provider.getClientSecretEncrypted()),
                provider.getScopes(),
                provider.getEmailVerifiedClaim(),
                provider.isEnabled(),
                linkedUserCount,
                callbackUrl,
                provider.getCreatedAt(),
                provider.getUpdatedAt());
    }
}
