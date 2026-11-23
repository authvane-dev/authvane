package com.company.brehon.service;

import com.company.brehon.dto.PlatformLoginRequest;
import com.company.brehon.dto.TokenResponse;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
