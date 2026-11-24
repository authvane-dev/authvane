package com.brehon.core.service;

import com.brehon.core.dto.PlatformLoginRequest;
import com.brehon.core.dto.TokenResponse;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
