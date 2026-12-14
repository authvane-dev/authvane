package dev.authvane.core.dto;

import dev.authvane.core.model.IdentityProviderType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Enabled federated identity provider summary for client sign-in")
public record IdentityProviderSummaryResponse(
        String alias, String displayName, IdentityProviderType providerType) {}
