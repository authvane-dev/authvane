package dev.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to load OpenID Connect discovery metadata for an issuer")
public record IdentityProviderDiscoveryRequest(
        @NotBlank(message = "Issuer URL is required") @Size(max = 500) String issuer) {}
