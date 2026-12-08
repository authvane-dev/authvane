package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "App logout request")
public record AppLogoutRequest(
        String clientId,
        @NotBlank(message = "Refresh token is required") String refreshToken,
        @Size(max = 2000) String postLogoutRedirectUri) {

    public AppLogoutRequest(String clientId, String refreshToken) {
        this(clientId, refreshToken, null);
    }
}
