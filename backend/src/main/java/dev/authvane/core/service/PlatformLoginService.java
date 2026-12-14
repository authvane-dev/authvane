package dev.authvane.core.service;

import dev.authvane.core.dto.MfaSetupResponse;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.dto.PlatformMfaVerifyRequest;
import dev.authvane.core.dto.TokenResponse;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public MfaSetupResponse setupPlatformMfa(String mfaToken);

    public TokenResponse verifyPlatformMfa(PlatformMfaVerifyRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
