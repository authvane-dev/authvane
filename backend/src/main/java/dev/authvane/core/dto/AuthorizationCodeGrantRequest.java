package dev.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Exchange a one-time federated authorization code for app tokens")
public record AuthorizationCodeGrantRequest(
        @NotBlank String clientId,
        @NotBlank String code,
        @NotBlank String codeVerifier,
        @NotBlank String redirectUri,
        String scope,
        @Size(max = 200) String nonce)
        implements TokenRequest {

    public AuthorizationCodeGrantRequest(
            String clientId, String code, String codeVerifier, String redirectUri) {
        this(clientId, code, codeVerifier, redirectUri, null, null);
    }
}
