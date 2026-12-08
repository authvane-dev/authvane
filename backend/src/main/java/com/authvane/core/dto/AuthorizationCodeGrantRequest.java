package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Exchange a one-time federated authorization code for app tokens")
public record AuthorizationCodeGrantRequest(
        @NotBlank String clientId,
        @NotBlank String code,
        @NotBlank String codeVerifier,
        @NotBlank String redirectUri)
        implements TokenRequest {}
