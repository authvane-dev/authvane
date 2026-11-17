package com.company.uaa.service.token;

import com.company.uaa.model.entity.VerificationToken;
import com.company.uaa.model.enums.VerificationTokenType;

public interface VerificationTokenService {
    public String issue(VerificationTokenType type, VerificationOwner owner);
    public VerificationOwner consume(VerificationTokenType expectedType, String rawToken);
}
