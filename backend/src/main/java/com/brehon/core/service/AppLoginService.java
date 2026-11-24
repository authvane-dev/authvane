package com.brehon.core.service;

import com.brehon.core.dto.AppLoginRequest;
import com.brehon.core.dto.AppRefreshRequest;
import com.brehon.core.dto.TokenResponse;

public interface AppLoginService {
    public TokenResponse login(
            String appSlug,
            AppLoginRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);

    public TokenResponse refresh(
            String appSlug,
            AppRefreshRequest request,
            String authorizationHeader,
            String originHeader);

    public void logout(
            String appSlug,
            AppRefreshRequest request,
            String authorizationHeader,
            String originHeader);
}
