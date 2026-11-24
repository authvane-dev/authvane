package com.authvane.core.service;

import com.authvane.core.model.VerificationTokenType;

public interface VerificationTokenService {
    public String issue(VerificationTokenType type, VerificationOwner owner);

    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken);
}
