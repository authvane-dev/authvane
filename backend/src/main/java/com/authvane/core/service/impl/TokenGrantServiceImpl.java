package com.authvane.core.service.impl;

import com.authvane.core.dto.AppLoginRequest;
import com.authvane.core.dto.AppRefreshRequest;
import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.RefreshTokenGrantRequest;
import com.authvane.core.dto.TokenRequest;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.service.AppLoginService;
import com.authvane.core.service.TokenGrantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenGrantServiceImpl implements TokenGrantService {

    private final AppLoginService appLoginService;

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
                            appSlug,
                            AppLoginRequest.builder()
                                    .clientId(passwordGrant.clientId())
                                    .email(passwordGrant.email())
                                    .password(passwordGrant.password())
                                    .build(),
                            authorizationHeader,
                            originHeader,
                            clientIp);
            case RefreshTokenGrantRequest refreshGrant ->
                    appLoginService.refresh(
                            appSlug,
                            AppRefreshRequest.builder()
                                    .clientId(refreshGrant.clientId())
                                    .refreshToken(refreshGrant.refreshToken())
                                    .build(),
                            authorizationHeader,
                            originHeader);
        };
    }
}
