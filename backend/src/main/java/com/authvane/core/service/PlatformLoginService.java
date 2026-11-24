package com.authvane.core.service;

import com.authvane.core.dto.PlatformLoginRequest;
import com.authvane.core.dto.TokenResponse;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
