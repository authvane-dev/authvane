package com.authvane.core.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "MFA TOTP verification grant request")
public record MfaOtpGrantRequest(
        String clientId,
        @NotBlank(message = "MFA token is required") String mfaToken,
        @NotBlank(message = "Verification code is required") String code)
        implements TokenRequest {}
