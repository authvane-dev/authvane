package com.company.uaa.service.token;

import com.company.uaa.model.enums.RevocationReason;

public interface RefreshTokenService {
    public String startSession(SessionSubject subject);

    public RotationResult rotate(String rawToken, String expectedClientId);

    public void revokeSession(String rawToken, RevocationReason reason);
}
