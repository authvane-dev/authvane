package com.authvane.core.service.impl;

import com.authvane.core.service.ExternalIdentity;
import com.authvane.core.service.FederatedIdentityVerificationException;
import com.authvane.core.service.FederatedIdentityVerifier;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyType;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OidcIdTokenVerifier implements FederatedIdentityVerifier {

    private static final Duration JWKS_CACHE_TTL = Duration.ofHours(1);
    private static final Duration UNKNOWN_KID_COOLDOWN = Duration.ofSeconds(60);
    private static final long CLOCK_SKEW_SECONDS = 60L;

    private final IdentityProviderHttpClient httpClient;
    private final Clock clock;

    private final ConcurrentHashMap<String, CachedJwks> jwksCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> lastUnknownKidRefetch =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> jwksLocks = new ConcurrentHashMap<>();

    @Override
    public ExternalIdentity verifyIdToken(
            String idToken,
            String expectedIssuer,
            String expectedClientId,
            String expectedNonce,
            String jwksUri,
            String emailVerifiedClaim) {
        if (idToken == null || idToken.isBlank()) {
            throw invalidProviderResponse("ID token is missing");
        }

        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(idToken);
        } catch (ParseException e) {
            throw invalidProviderResponse("Malformed ID token");
        }

        JWSHeader header = jwt.getHeader();
        JWSAlgorithm alg = header.getAlgorithm();
        if (!JWSAlgorithm.RS256.equals(alg) && !JWSAlgorithm.ES256.equals(alg)) {
            throw invalidProviderResponse("Unsupported ID token signing algorithm: " + alg);
        }

        verifySignature(jwt, alg, header.getKeyID(), jwksUri);

        JWTClaimsSet claims;
        try {
            claims = jwt.getJWTClaimsSet();
        } catch (ParseException e) {
            throw invalidProviderResponse("Malformed ID token claims");
        }

        validateClaims(claims, expectedIssuer, expectedClientId, expectedNonce);

        String verifiedClaimName =
                (emailVerifiedClaim != null && !emailVerifiedClaim.isBlank())
                        ? emailVerifiedClaim.trim()
                        : "email_verified";
        Object verifiedValue = claims.getClaim(verifiedClaimName);
        if (!(verifiedValue instanceof Boolean verified) || !verified) {
            throw new FederatedIdentityVerificationException(
                    FederatedIdentityVerificationException.EMAIL_NOT_VERIFIED,
                    "External email address is not verified");
        }

        try {
            return new ExternalIdentity(
                    claims.getSubject(),
                    claims.getStringClaim("email"),
                    claims.getStringClaim("given_name"),
                    claims.getStringClaim("family_name"));
        } catch (ParseException e) {
            throw invalidProviderResponse("Invalid profile claims in ID token");
        }
    }

    private void verifySignature(SignedJWT jwt, JWSAlgorithm alg, String kid, String jwksUri) {
        JWKSet jwkSet = getOrFetchJwks(jwksUri);
        List<JWK> candidates = selectMatchingKeys(jwkSet, alg, kid);

        if (candidates.isEmpty() && kid != null && !kid.isBlank()) {
            jwkSet = refetchForUnknownKidIfAllowed(jwksUri, kid);
            candidates = selectMatchingKeys(jwkSet, alg, kid);
        }

        for (JWK key : candidates) {
            if (verifyWithKey(jwt, alg, key)) {
                return;
            }
        }
        throw invalidProviderResponse("ID token signature verification failed");
    }

    private JWKSet getOrFetchJwks(String jwksUri) {
        Instant now = clock.instant();
        CachedJwks cached = jwksCache.get(jwksUri);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.jwkSet();
        }

        Object lock = jwksLocks.computeIfAbsent(jwksUri, k -> new Object());
        synchronized (lock) {
            Instant insideNow = clock.instant();
            CachedJwks recheck = jwksCache.get(jwksUri);
            if (recheck != null && recheck.expiresAt().isAfter(insideNow)) {
                return recheck.jwkSet();
            }
            return fetchAndCacheJwks(jwksUri, insideNow);
        }
    }

    private JWKSet refetchForUnknownKidIfAllowed(String jwksUri, String kid) {
        Object lock = jwksLocks.computeIfAbsent(jwksUri, k -> new Object());
        synchronized (lock) {
            Instant now = clock.instant();
            CachedJwks existing = jwksCache.get(jwksUri);
            if (existing != null && existing.jwkSet().getKeyByKeyId(kid) != null) {
                return existing.jwkSet();
            }
            Instant lastRefetch = lastUnknownKidRefetch.get(jwksUri);
            if (lastRefetch != null
                    && Duration.between(lastRefetch, now).compareTo(UNKNOWN_KID_COOLDOWN) < 0) {
                return existing != null ? existing.jwkSet() : new JWKSet();
            }
            lastUnknownKidRefetch.put(jwksUri, now);
            return fetchAndCacheJwks(jwksUri, now);
        }
    }

    private JWKSet fetchAndCacheJwks(String jwksUri, Instant now) {
        String rawJson = httpClient.fetchJwks(jwksUri);
        JWKSet parsed;
        try {
            parsed = JWKSet.parse(rawJson);
        } catch (ParseException e) {
            throw invalidProviderResponse("Provider JWKS is invalid");
        }
        jwksCache.put(jwksUri, new CachedJwks(parsed, now.plus(JWKS_CACHE_TTL)));
        return parsed;
    }

    private List<JWK> selectMatchingKeys(JWKSet jwkSet, JWSAlgorithm alg, String kid) {
        KeyType expectedType = JWSAlgorithm.RS256.equals(alg) ? KeyType.RSA : KeyType.EC;
        return jwkSet.getKeys().stream()
                .filter(k -> expectedType.equals(k.getKeyType()))
                .filter(
                        k ->
                                kid == null
                                        || kid.isBlank()
                                        || Objects.equals(kid, k.getKeyID()))
                .toList();
    }

    private boolean verifyWithKey(SignedJWT jwt, JWSAlgorithm alg, JWK key) {
        try {
            if (JWSAlgorithm.RS256.equals(alg) && key instanceof RSAKey rsaKey) {
                return jwt.verify(new RSASSAVerifier(rsaKey.toRSAPublicKey()));
            }
            if (JWSAlgorithm.ES256.equals(alg) && key instanceof ECKey ecKey) {
                return jwt.verify(new ECDSAVerifier(ecKey.toECPublicKey()));
            }
            return false;
        } catch (JOSEException e) {
            return false;
        }
    }

    private void validateClaims(
            JWTClaimsSet claims,
            String expectedIssuer,
            String expectedClientId,
            String expectedNonce) {
        if (!Objects.equals(expectedIssuer, claims.getIssuer())) {
            throw invalidProviderResponse("ID token issuer mismatch");
        }

        List<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(expectedClientId)) {
            throw invalidProviderResponse("ID token audience mismatch");
        }
        if (audience.size() > 1) {
            try {
                String azp = claims.getStringClaim("azp");
                if (!Objects.equals(expectedClientId, azp)) {
                    throw invalidProviderResponse("ID token authorized party (azp) mismatch");
                }
            } catch (ParseException e) {
                throw invalidProviderResponse("Invalid azp claim in ID token");
            }
        }

        Instant now = clock.instant();
        Date exp = claims.getExpirationTime();
        if (exp == null || exp.toInstant().isBefore(now.minusSeconds(CLOCK_SKEW_SECONDS))) {
            throw invalidProviderResponse("ID token has expired");
        }

        Date iat = claims.getIssueTime();
        if (iat == null || iat.toInstant().isAfter(now.plusSeconds(CLOCK_SKEW_SECONDS))) {
            throw invalidProviderResponse("ID token issued-at time is invalid");
        }

        try {
            String nonce = claims.getStringClaim("nonce");
            if (expectedNonce == null
                    || expectedNonce.isBlank()
                    || !Objects.equals(expectedNonce, nonce)) {
                throw invalidProviderResponse("ID token nonce mismatch");
            }

            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                throw invalidProviderResponse("ID token subject is missing");
            }

            String email = claims.getStringClaim("email");
            if (email == null || email.isBlank()) {
                throw invalidProviderResponse("ID token email claim is missing");
            }
        } catch (ParseException e) {
            throw invalidProviderResponse("Invalid string claim in ID token");
        }
    }

    private static FederatedIdentityVerificationException invalidProviderResponse(String message) {
        return new FederatedIdentityVerificationException(
                FederatedIdentityVerificationException.INVALID_PROVIDER_RESPONSE, message);
    }

    private record CachedJwks(JWKSet jwkSet, Instant expiresAt) {}
}
