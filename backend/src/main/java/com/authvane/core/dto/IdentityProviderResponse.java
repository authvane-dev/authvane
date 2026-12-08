package com.authvane.core.dto;

import com.authvane.core.model.IdentityProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Identity provider configuration response (never includes client secret)")
public record IdentityProviderResponse(
        UUID id,
        UUID appId,
        String alias,
        String displayName,
        IdentityProviderType providerType,
        String issuer,
        String authorizationEndpoint,
        String tokenEndpoint,
        String jwksUri,
        String endSessionEndpoint,
        String clientId,
        boolean clientSecretSet,
        String scopes,
        String emailVerifiedClaim,
        boolean enabled,
        long linkedUserCount,
        String callbackUrl,
        Instant createdAt,
        Instant updatedAt) {}
