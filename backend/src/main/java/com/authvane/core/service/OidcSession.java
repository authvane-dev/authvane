package com.authvane.core.service;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/** OIDC session attributes carried into ID token and access token issuance. */
public record OidcSession(Set<OidcScope> scopes, Optional<String> nonce, Instant authTime) {

    public static OidcSession empty(Instant authTime) {
        return new OidcSession(Set.of(), Optional.empty(), authTime);
    }
}
