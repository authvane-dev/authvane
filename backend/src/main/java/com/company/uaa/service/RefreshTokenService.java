package com.company.uaa.service.token;

import com.company.uaa.model.enums.RevocationReason;
import java.util.UUID;

public interface RefreshTokenService {
    public String startSession(SessionSubject subject);

    public RotationResult rotate(String rawToken, String expectedClientId, UUID expectedAppId);

    public void revokeSession(String rawToken, RevocationReason reason, UUID expectedAppId);
}
