package com.company.uaa.service;

import com.company.uaa.dto.AppLoginRequest;
import com.company.uaa.dto.AppRefreshRequest;
import com.company.uaa.dto.TokenResponse;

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
