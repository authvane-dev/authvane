package dev.authvane.core.service;

import dev.authvane.core.dto.AppLogoutRequest;
import dev.authvane.core.dto.AppMfaSetupRequest;
import dev.authvane.core.dto.LogoutResponse;
import dev.authvane.core.dto.MfaOtpGrantRequest;
import dev.authvane.core.dto.MfaRecoveryCodeGrantRequest;
import dev.authvane.core.dto.MfaSetupResponse;
import dev.authvane.core.dto.PasswordGrantRequest;
import dev.authvane.core.dto.RefreshTokenGrantRequest;
import dev.authvane.core.dto.TokenResponse;

public interface AppLoginService {
    TokenResponse login(
            String appSlug,
            PasswordGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);

    MfaSetupResponse setupAppMfa(
            String appSlug,
            AppMfaSetupRequest request,
            String authorizationHeader,
            String originHeader);

    TokenResponse verifyMfaOtp(
            String appSlug,
            MfaOtpGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);

    TokenResponse verifyMfaRecoveryCode(
            String appSlug,
            MfaRecoveryCodeGrantRequest request,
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
