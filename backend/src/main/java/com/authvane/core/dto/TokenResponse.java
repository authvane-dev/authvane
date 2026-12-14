package com.authvane.core.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> mfaRecoveryCodes;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String idToken;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String scope;

    public TokenResponse(String accessToken, String refreshToken, long expiresIn) {
        this(accessToken, refreshToken, "Bearer", expiresIn, 0L, null, null, null);
    }

    public TokenResponse(
            String accessToken, String refreshToken, long expiresIn, long refreshExpiresIn) {
        this(accessToken, refreshToken, "Bearer", expiresIn, refreshExpiresIn, null, null, null);
    }

    public TokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresIn,
            long refreshExpiresIn) {
        this(accessToken, refreshToken, tokenType, expiresIn, refreshExpiresIn, null, null, null);
    }

    public TokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresIn,
            long refreshExpiresIn,
            List<String> mfaRecoveryCodes) {
        this(
                accessToken,
                refreshToken,
                tokenType,
                expiresIn,
                refreshExpiresIn,
                mfaRecoveryCodes,
                null,
                null);
    }
}
