package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "App logout request")
public record AppLogoutRequest(
        String clientId, @NotBlank(message = "Refresh token is required") String refreshToken) {}
