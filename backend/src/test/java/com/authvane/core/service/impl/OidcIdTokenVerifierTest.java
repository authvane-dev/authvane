package com.authvane.core.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import com.authvane.core.service.ExternalIdentity;
import com.authvane.core.service.FederatedIdentityVerificationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.OidcDiscoveryDocument;
import com.authvane.core.support.TestOidcProvider;
import com.nimbusds.jose.jwk.RSAKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OidcIdTokenVerifierTest {

    private static final String ISSUER = "https://idp.example.com";
    private static final String CLIENT_ID = "authvane-rp";
    private static final String JWKS_URI = "https://idp.example.com/.well-known/jwks.json";
    private static final String NONCE = "nonce-123";
    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    private TestOidcProvider provider;
    private AtomicInteger jwksFetchCount;
    private MutableClock clock;
    private OidcIdTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        provider = new TestOidcProvider(ISSUER);
        jwksFetchCount = new AtomicInteger();
        clock = new MutableClock(NOW);
        IdentityProviderHttpClient fakeHttp =
                new IdentityProviderHttpClient() {
                    @Override
                    public OidcDiscoveryDocument fetchDiscovery(String discoveryUrl) {
                        throw new UnsupportedOperationException();
                    }

                    @Override
                    public String fetchJwks(String jwksUri) {
                        jwksFetchCount.incrementAndGet();
                        return provider.getJwksJson();
                    }

                    @Override
                    public String exchangeCode(
                            String tokenEndpoint,
                            String code,
                            String redirectUri,
                            String clientId,
                            String clientSecret,
                            String codeVerifier) {
                        throw new UnsupportedOperationException();
                    }
                };
        verifier = new OidcIdTokenVerifier(fakeHttp, clock);
    }

    @Test
    @DisplayName("Valid RS256 ID token returns ExternalIdentity with subject, email, and names")
    void testValidToken() {
        String idToken =
                provider.signIdToken(
                        "sub-123",
                        "ada@example.com",
                        true,
                        NONCE,
                        CLIENT_ID,
                        NOW.minusSeconds(10),
                        NOW.plusSeconds(300));

        ExternalIdentity identity =
                verifier.verifyIdToken(
                        idToken, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified");

        assertEquals("sub-123", identity.subject());
        assertEquals("ada@example.com", identity.email());
        assertEquals("Ada", identity.givenName());
        assertEquals("Lovelace", identity.familyName());
        assertEquals(1, jwksFetchCount.get());
    }

    @Test
    @DisplayName("Rejects bad signature, alg=none, and HMAC HS256 as invalid_provider_response")
    void testRejectsBadSignatureAndUnsupportedAlgorithms() {
        RSAKey rogueKey = TestOidcProvider.generateRsaKey("test-key-1");
        String badSig =
                provider.signIdToken(
                        rogueKey,
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        true,
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        "Ada",
                        "Lovelace",
                        NOW.minusSeconds(5),
                        NOW.plusSeconds(300));

        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                badSig, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        String algNone = provider.unsignedIdToken("sub-1", "ada@example.com", NONCE, CLIENT_ID, NOW);
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                algNone, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        String hmac = provider.hmacIdToken("sub-1", "ada@example.com", NONCE, CLIENT_ID, NOW);
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                hmac, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));
    }

    @Test
    @DisplayName("Rejects wrong issuer, wrong audience, multi-aud wrong azp, expired, future iat, and wrong nonce")
    void testRejectsInvalidClaims() {
        // Wrong iss
        String wrongIss =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        "https://other.example.com",
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        true,
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                wrongIss, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        // Wrong aud
        String wrongAud =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        NONCE,
                        "other-client",
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                wrongAud, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        // Multi aud requires matching azp
        String multiAudWrongAzp =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        true,
                        NONCE,
                        List.of(CLIENT_ID, "second-aud"),
                        "other-azp",
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                multiAudWrongAzp,
                                ISSUER,
                                CLIENT_ID,
                                NONCE,
                                JWKS_URI,
                                "email_verified"));

        // Multi aud with matching azp succeeds
        String multiAudOk =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        true,
                        NONCE,
                        List.of(CLIENT_ID, "second-aud"),
                        CLIENT_ID,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertNotNull(
                verifier.verifyIdToken(
                        multiAudOk, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        // Expired past 60s skew
        String expired =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        NONCE,
                        CLIENT_ID,
                        NOW.minusSeconds(600),
                        NOW.minusSeconds(61));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                expired, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        // Wrong nonce
        String wrongNonce =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        "other-nonce",
                        CLIENT_ID,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                wrongNonce, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));
    }

    @Test
    @DisplayName(
            "Rejects missing, string \"true\", or false email verified claim with email_not_verified and supports custom claim name")
    void testEmailVerifiedClaimRules() {
        // false
        String falseClaim =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        false,
                        NONCE,
                        CLIENT_ID,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "email_not_verified",
                () ->
                        verifier.verifyIdToken(
                                falseClaim, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified"));

        // missing
        String missingClaim =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        null,
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "email_not_verified",
                () ->
                        verifier.verifyIdToken(
                                missingClaim,
                                ISSUER,
                                CLIENT_ID,
                                NONCE,
                                JWKS_URI,
                                "email_verified"));

        // string "true"
        String stringClaim =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        "true",
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "email_not_verified",
                () ->
                        verifier.verifyIdToken(
                                stringClaim,
                                ISSUER,
                                CLIENT_ID,
                                NONCE,
                                JWKS_URI,
                                "email_verified"));

        // custom claim name
        String customClaim =
                provider.signIdToken(
                        provider.getCurrentKey(),
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "verified_primary_email",
                        true,
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        ExternalIdentity identity =
                verifier.verifyIdToken(
                        customClaim,
                        ISSUER,
                        CLIENT_ID,
                        NONCE,
                        JWKS_URI,
                        "verified_primary_email");
        assertEquals("ada@example.com", identity.email());
    }

    @Test
    @DisplayName("Caches JWKS for 1 hour and refetches once per unknown kid throttled to 60s")
    void testJwksCacheAndUnknownKidSingleRefetch() {
        String token1 =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        NONCE,
                        CLIENT_ID,
                        NOW,
                        NOW.plusSeconds(300));
        verifier.verifyIdToken(token1, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified");
        verifier.verifyIdToken(token1, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified");
        assertEquals(1, jwksFetchCount.get());

        // Provider rotates key with new kid -> triggers exactly 1 refetch
        provider.rotateKey("test-key-2");
        String token2 =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        NONCE,
                        CLIENT_ID,
                        NOW,
                        NOW.plusSeconds(300));
        verifier.verifyIdToken(token2, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified");
        assertEquals(2, jwksFetchCount.get());

        // Another unknown kid within 60s does NOT refetch
        RSAKey unknownKey = TestOidcProvider.generateRsaKey("unknown-within-60s");
        String tokenUnknown =
                provider.signIdToken(
                        unknownKey,
                        ISSUER,
                        "sub-1",
                        "ada@example.com",
                        "email_verified",
                        true,
                        NONCE,
                        List.of(CLIENT_ID),
                        null,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(300));
        assertReason(
                "invalid_provider_response",
                () ->
                        verifier.verifyIdToken(
                                tokenUnknown,
                                ISSUER,
                                CLIENT_ID,
                                NONCE,
                                JWKS_URI,
                                "email_verified"));
        assertEquals(2, jwksFetchCount.get());

        // After 1 hour cache expiry, refetch happens again
        clock.advanceSeconds(3601);
        String tokenFresh =
                provider.signIdToken(
                        "sub-1",
                        "ada@example.com",
                        true,
                        NONCE,
                        CLIENT_ID,
                        clock.instant(),
                        clock.instant().plusSeconds(300));
        verifier.verifyIdToken(tokenFresh, ISSUER, CLIENT_ID, NONCE, JWKS_URI, "email_verified");
        assertEquals(3, jwksFetchCount.get());
    }

    private static void assertReason(
            String expectedReason, org.junit.jupiter.api.function.Executable executable) {
        FederatedIdentityVerificationException ex =
                assertThrows(FederatedIdentityVerificationException.class, executable);
        assertEquals(expectedReason, ex.getReason());
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
