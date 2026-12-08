package com.authvane.core.service;

import com.authvane.core.dto.IdentityProviderSummaryResponse;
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
}
