package com.company.brehon.service;

import com.company.brehon.model.VerificationTokenType;

public interface VerificationTokenService {
    public String issue(VerificationTokenType type, VerificationOwner owner);

    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken);
}
