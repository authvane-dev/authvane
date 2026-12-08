package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Refresh token grant request")
public record RefreshTokenGrantRequest(
        String clientId, @NotBlank(message = "Refresh token is required") String refreshToken)
        implements TokenRequest {}
