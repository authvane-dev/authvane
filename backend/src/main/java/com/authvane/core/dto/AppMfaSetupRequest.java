package com.authvane.core.dto;

import jakarta.validation.constraints.NotBlank;

public record AppMfaSetupRequest(
        String clientId, @NotBlank(message = "MFA token is required") String mfaToken) {}
