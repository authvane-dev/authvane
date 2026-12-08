package com.authvane.core.service;

import com.authvane.core.dto.AppLogoutRequest;
import com.authvane.core.dto.LogoutResponse;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.RefreshTokenGrantRequest;
import com.authvane.core.dto.TokenResponse;

public interface AppLoginService {
    TokenResponse login(
            String appSlug,
            PasswordGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);

    TokenResponse refresh(
            String appSlug,
            RefreshTokenGrantRequest request,
            String authorizationHeader,
            String originHeader);

    LogoutResponse logout(
            String appSlug,
            AppLogoutRequest request,
            String authorizationHeader,
            String originHeader);
}
