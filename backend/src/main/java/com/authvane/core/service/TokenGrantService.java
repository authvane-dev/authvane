package com.authvane.core.service;

import com.authvane.core.dto.TokenRequest;
import com.authvane.core.dto.TokenResponse;

public interface TokenGrantService {

    TokenResponse issue(
            String appSlug,
            TokenRequest request,
            String authorizationHeader,
            String originHeader,
            String clientIp);
}
