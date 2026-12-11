package com.authvane.core.service.impl;

import com.authvane.core.dto.AuthorizationCodeGrantRequest;
import com.authvane.core.dto.MfaOtpGrantRequest;
import com.authvane.core.dto.MfaRecoveryCodeGrantRequest;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.RefreshTokenGrantRequest;
import com.authvane.core.dto.TokenRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.service.AppLoginService;
import com.authvane.core.service.FederatedLoginService;
import com.authvane.core.service.TokenGrantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenGrantServiceImpl implements TokenGrantService {

    private final AppLoginService appLoginService;
    private final FederatedLoginService federatedLoginService;

    @Override
    public TokenResponse issue(
            String appSlug,
            TokenRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp) {
        return switch (request) {
            case PasswordGrantRequest passwordGrant ->
                    appLoginService.login(
                            appSlug, passwordGrant, authorizationHeader, originHeader, clientIp);
            case RefreshTokenGrantRequest refreshGrant ->
                    appLoginService.refresh(
                            appSlug, refreshGrant, authorizationHeader, originHeader);
            case AuthorizationCodeGrantRequest authCodeGrant ->
                    federatedLoginService.exchangeAuthorizationCode(
                            appSlug, authCodeGrant, authorizationHeader, originHeader, clientIp);
            case MfaOtpGrantRequest mfaOtpGrant ->
                    appLoginService.verifyMfaOtp(
                            appSlug, mfaOtpGrant, authorizationHeader, originHeader, clientIp);
            case MfaRecoveryCodeGrantRequest mfaRecoveryGrant ->
                    appLoginService.verifyMfaRecoveryCode(
                            appSlug, mfaRecoveryGrant, authorizationHeader, originHeader, clientIp);
        };
    }
}
