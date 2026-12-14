package dev.authvane.core.service.impl;

import dev.authvane.core.dto.AuthorizationCodeGrantRequest;
import dev.authvane.core.dto.MfaOtpGrantRequest;
import dev.authvane.core.dto.MfaRecoveryCodeGrantRequest;
import dev.authvane.core.dto.PasswordGrantRequest;
import dev.authvane.core.dto.RefreshTokenGrantRequest;
import dev.authvane.core.dto.TokenRequest;
import dev.authvane.core.dto.TokenResponse;
import dev.authvane.core.service.AppLoginService;
import dev.authvane.core.service.FederatedLoginService;
import dev.authvane.core.service.TokenGrantService;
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
