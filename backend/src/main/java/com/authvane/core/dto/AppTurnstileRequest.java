package com.authvane.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppTurnstileRequest {

    @NotBlank(message = "Site key is required")
    @Size(max = 100, message = "Site key must be at most 100 characters")
    private String siteKey;

    @NotBlank(message = "Secret key is required")
    @Size(max = 200, message = "Secret key must be at most 200 characters")
    private String secretKey;
}
