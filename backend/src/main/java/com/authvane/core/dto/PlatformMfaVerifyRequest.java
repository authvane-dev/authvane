package com.authvane.core.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlatformMfaVerifyRequest {
    @NotBlank(message = "MFA token is required")
    private String mfaToken;

    private String code;
    private String recoveryCode;
}
