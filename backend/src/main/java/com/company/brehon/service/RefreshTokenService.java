package com.company.brehon.service;

import com.company.brehon.model.RevocationReason;
import java.util.UUID;

public interface RefreshTokenService {
    public String startSession(SessionSubject subject);

    public RotationResult rotate(String rawToken, String expectedClientId, UUID expectedAppId);

    public void revokeSession(String rawToken, RevocationReason reason, UUID expectedAppId);
}
