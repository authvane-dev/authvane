package com.company.uaa.service.auth;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.TokenResponse;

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
