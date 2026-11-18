package com.company.uaa.service;

import com.company.uaa.dto.PlatformLoginRequest;
import com.company.uaa.dto.TokenResponse;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
