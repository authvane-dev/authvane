package com.authvane.core.dto;

import com.authvane.core.model.IdentityProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to create a federated identity provider")
public record CreateIdentityProviderRequest(
        @NotBlank(message = "Alias is required")
                @Size(max = 100)
                @Pattern(
                        regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
                        message = "Alias must be lowercase alphanumeric with hyphens")
                String alias,
        @NotBlank(message = "Display name is required") @Size(max = 150) String displayName,
        @NotNull(message = "Provider type is required") IdentityProviderType providerType,
        @NotBlank(message = "Issuer URL is required") @ValidProviderUrl String issuer,
        @NotBlank(message = "Authorization endpoint is required") @ValidProviderUrl
                String authorizationEndpoint,
        @NotBlank(message = "Token endpoint is required") @ValidProviderUrl String tokenEndpoint,
        @NotBlank(message = "JWKS URI is required") @ValidProviderUrl String jwksUri,
        @ValidProviderUrl String endSessionEndpoint,
        @NotBlank(message = "Client ID is required") @Size(max = 255) String clientId,
        @Size(max = 500) String clientSecret,
        @Size(max = 500) String scopes,
        @Size(max = 100) String emailVerifiedClaim,
        Boolean enabled) {}
