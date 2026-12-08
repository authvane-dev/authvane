package com.authvane.core.service;

public interface FederatedIdentityVerifier {

    ExternalIdentity verifyIdToken(
            String idToken,
            String expectedIssuer,
            String expectedClientId,
            String expectedNonce,
            String jwksUri,
            String emailVerifiedClaim);
}
