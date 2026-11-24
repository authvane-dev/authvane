package com.authvane.core.service;

import com.authvane.core.dto.AppLoginRequest;
import com.authvane.core.dto.AppRefreshRequest;
import com.authvane.core.dto.TokenResponse;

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
