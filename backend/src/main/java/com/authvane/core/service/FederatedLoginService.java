package com.authvane.core.service;

import com.authvane.core.dto.AuthorizationCodeGrantRequest;
import com.authvane.core.dto.IdentityProviderSummaryResponse;
import com.authvane.core.dto.TokenResponse;
import java.net.URI;
import java.util.List;

public interface FederatedLoginService {

    List<IdentityProviderSummaryResponse> listEnabledProviders(String appSlug, String clientId);

    URI authorize(
            String appSlug,
            String providerAlias,
            String clientId,
            String redirectUri,
            String codeChallenge,
            String codeChallengeMethod,
            String state,
            String tenantSlug);

    URI callback(
            String appSlug,
            String providerAlias,
            String code,
            String state,
            String error,
            String errorDescription);

    TokenResponse exchangeAuthorizationCode(
            String appSlug,
            AuthorizationCodeGrantRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
