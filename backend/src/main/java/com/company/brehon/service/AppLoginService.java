package com.company.brehon.service;

import com.company.brehon.dto.AppLoginRequest;
import com.company.brehon.dto.AppRefreshRequest;
import com.company.brehon.dto.TokenResponse;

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
