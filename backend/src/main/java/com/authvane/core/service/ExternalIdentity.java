package com.authvane.core.service;

/** Verified identity attributes extracted from an external OIDC ID token. */
public record ExternalIdentity(
        String subject, String email, String givenName, String familyName) {}
