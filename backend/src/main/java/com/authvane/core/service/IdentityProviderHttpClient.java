package com.authvane.core.service;

public interface IdentityProviderHttpClient {

    OidcDiscoveryDocument fetchDiscovery(String discoveryUrl);

    String fetchJwks(String jwksUri);

    String exchangeCode(
            String tokenEndpoint,
            String code,
            String redirectUri,
            String clientId,
            String clientSecret,
            String codeVerifier);
}
