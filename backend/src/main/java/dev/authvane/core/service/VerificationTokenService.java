package dev.authvane.core.service;

import dev.authvane.core.model.VerificationTokenType;

public interface VerificationTokenService {
    public String issue(VerificationTokenType type, VerificationOwner owner);

    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken);
}
