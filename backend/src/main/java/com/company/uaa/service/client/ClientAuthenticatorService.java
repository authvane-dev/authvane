package com.company.uaa.service.client;

import java.util.UUID;

public interface ClientAuthenticatorService {
    public AuthenticatedClient authenticate(
            UUID appId,
            String clientIdOrNull,
            String authorizationHeaderOrNull,
            String originHeaderOrNull);

    public AuthenticatedClient authenticatePublic(
            UUID appId, String clientId, String originHeaderOrNull);

    public AuthenticatedClient authenticateConfidential(UUID appId, String authorizationHeader);
}
