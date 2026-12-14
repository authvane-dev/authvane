package dev.authvane.core.service;

/**
 * Raised when outbound communication with an external identity provider fails or returns an invalid
 * or oversized response. Messages must never contain secrets, codes, tokens, or response bodies.
 */
public class IdentityProviderCommunicationException extends RuntimeException {

    public IdentityProviderCommunicationException(String message) {
        super(message);
    }

    public IdentityProviderCommunicationException(String message, Throwable cause) {
        super(message, cause);
    }
}
