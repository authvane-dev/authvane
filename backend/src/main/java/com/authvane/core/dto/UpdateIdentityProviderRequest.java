package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to partially update a federated identity provider")
public record UpdateIdentityProviderRequest(
        @Size(max = 150) String displayName,
        @ValidProviderUrl String issuer,
        @ValidProviderUrl String authorizationEndpoint,
        @ValidProviderUrl String tokenEndpoint,
        @ValidProviderUrl String jwksUri,
        @Size(max = 1000) String endSessionEndpoint,
        @Size(max = 255) String clientId,
        @Size(max = 500) String clientSecret,
        @Size(max = 500) String scopes,
        @Size(max = 100) String emailVerifiedClaim,
        Boolean enabled) {}
