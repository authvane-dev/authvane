package com.company.uaa.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TokenResponse {
    private String accessToken;
    private String refreshToken;
    @Builder.Default private String tokenType = "Bearer";
    private long expiresIn;
    private long refreshExpiresIn;

    public TokenResponse(String accessToken, String refreshToken, long expiresIn) {
        this(accessToken, refreshToken, "Bearer", expiresIn, 0L);
    }

    public TokenResponse(
            String accessToken, String refreshToken, long expiresIn, long refreshExpiresIn) {
        this(accessToken, refreshToken, "Bearer", expiresIn, refreshExpiresIn);
    }
}
