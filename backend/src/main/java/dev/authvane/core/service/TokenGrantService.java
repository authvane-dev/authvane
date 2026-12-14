package dev.authvane.core.service;

import dev.authvane.core.dto.TokenRequest;
import dev.authvane.core.dto.TokenResponse;

public interface TokenGrantService {

    TokenResponse issue(
            String appSlug,
            TokenRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
