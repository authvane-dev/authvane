package com.brehon.core.service;

import com.brehon.core.model.VerificationTokenType;

public interface VerificationTokenService {
    public String issue(VerificationTokenType type, VerificationOwner owner);

    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken);
}
