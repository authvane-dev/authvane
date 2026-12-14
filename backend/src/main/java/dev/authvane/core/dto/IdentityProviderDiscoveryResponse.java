package dev.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Discovered OpenID Connect provider endpoints")
public record IdentityProviderDiscoveryResponse(
        String issuer,
        String authorizationEndpoint,
        String tokenEndpoint,
        String jwksUri,
        String endSessionEndpoint) {}
