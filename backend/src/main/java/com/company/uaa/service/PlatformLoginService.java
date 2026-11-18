package com.company.uaa.service.platform;

import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.platform.PlatformLoginRequest;

public interface PlatformLoginService {
    public TokenResponse login(PlatformLoginRequest request, String clientIp);

    public TokenResponse refresh(String refreshToken);

    public void logout(String refreshToken);
}
