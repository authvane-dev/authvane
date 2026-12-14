package dev.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "MFA recovery code verification grant request")
public record MfaRecoveryCodeGrantRequest(
        String clientId,
        @NotBlank(message = "MFA token is required") String mfaToken,
        @NotBlank(message = "Recovery code is required") String recoveryCode)
        implements TokenRequest {}
