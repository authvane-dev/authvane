package dev.authvane.core.service;

public interface IdentityProviderHttpClient {

    OidcDiscoveryDocument fetchDiscovery(String discoveryUrl);

    String fetchJwks(String jwksUri);

    /**
     * Exchanges an authorization code at the provider's token endpoint and returns the raw ID token
     * JWT.
     */
    String exchangeCode(
            String tokenEndpoint,
            String code,
            String redirectUri,
            String clientId,
            String clientSecret,
            String codeVerifier);
}
