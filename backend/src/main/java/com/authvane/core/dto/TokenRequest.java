package com.authvane.core.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import io.swagger.v3.oas.annotations.media.DiscriminatorMapping;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.PROPERTY,
        property = "grantType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = PasswordGrantRequest.class, name = "password"),
    @JsonSubTypes.Type(value = RefreshTokenGrantRequest.class, name = "refresh_token"),
    @JsonSubTypes.Type(value = AuthorizationCodeGrantRequest.class, name = "authorization_code"),
    @JsonSubTypes.Type(value = MfaOtpGrantRequest.class, name = "mfa_otp"),
    @JsonSubTypes.Type(value = MfaRecoveryCodeGrantRequest.class, name = "mfa_recovery_code")
})
@Schema(
        description = "Token request payload discriminated by grantType",
        discriminatorProperty = "grantType",
        discriminatorMapping = {
            @DiscriminatorMapping(value = "password", schema = PasswordGrantRequest.class),
            @DiscriminatorMapping(value = "refresh_token", schema = RefreshTokenGrantRequest.class),
            @DiscriminatorMapping(
                    value = "authorization_code",
                    schema = AuthorizationCodeGrantRequest.class),
            @DiscriminatorMapping(value = "mfa_otp", schema = MfaOtpGrantRequest.class),
            @DiscriminatorMapping(
                    value = "mfa_recovery_code",
                    schema = MfaRecoveryCodeGrantRequest.class)
        },
        oneOf = {
            PasswordGrantRequest.class,
            RefreshTokenGrantRequest.class,
            AuthorizationCodeGrantRequest.class,
            MfaOtpGrantRequest.class,
            MfaRecoveryCodeGrantRequest.class
        })
public sealed interface TokenRequest
        permits PasswordGrantRequest,
                RefreshTokenGrantRequest,
                AuthorizationCodeGrantRequest,
                MfaOtpGrantRequest,
                MfaRecoveryCodeGrantRequest {

    String clientId();
}
