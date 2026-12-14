package dev.authvane.core.service;

import lombok.Getter;

/** Thrown when an external OIDC ID token fails cryptographic or claim validation. */
@Getter
public class FederatedIdentityVerificationException extends RuntimeException {

    public static final String INVALID_PROVIDER_RESPONSE = "invalid_provider_response";
    public static final String EMAIL_NOT_VERIFIED = "email_not_verified";

    private final String reason;

    public FederatedIdentityVerificationException(String reason, String message) {
        super(message);
        this.reason = reason;
    }
}
