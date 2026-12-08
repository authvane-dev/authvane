package com.authvane.core.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Test helper that mints signed/unsigned OIDC ID tokens and serves JWKS JSON. */
public class TestOidcProvider {

    private final String issuer;
    private final List<JWK> keys = new ArrayList<>();
    private RSAKey currentKey;

    public TestOidcProvider(String issuer) {
        this.issuer = issuer;
        this.currentKey = generateRsaKey("test-key-1");
        this.keys.add(this.currentKey.toPublicJWK());
    }

    public String getIssuer() {
        return issuer;
    }

    public RSAKey getCurrentKey() {
        return currentKey;
    }

    public void rotateKey(String newKid) {
        this.currentKey = generateRsaKey(newKid);
        this.keys.add(this.currentKey.toPublicJWK());
    }

    public String getJwksJson() {
        return new JWKSet(keys).toString();
    }

    public String signIdToken(
            String subject,
            String email,
            Boolean emailVerified,
            String nonce,
            String audience,
            Instant issuedAt,
            Instant expiresAt) {
        return signIdToken(
                currentKey,
                issuer,
                subject,
                email,
                "email_verified",
                emailVerified,
                nonce,
                List.of(audience),
                null,
                "Ada",
                "Lovelace",
                issuedAt,
                expiresAt);
    }

    public String signIdToken(
            RSAKey signingKey,
            String iss,
            String subject,
            String email,
            String emailVerifiedClaimName,
            Object emailVerifiedValue,
            String nonce,
            List<String> audience,
            String azp,
            String givenName,
            String familyName,
            Instant issuedAt,
            Instant expiresAt) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder();
            if (iss != null) claims.issuer(iss);
            if (subject != null) claims.subject(subject);
            if (audience != null) claims.audience(audience);
            if (azp != null) claims.claim("azp", azp);
            if (nonce != null) claims.claim("nonce", nonce);
            if (email != null) claims.claim("email", email);
            if (emailVerifiedClaimName != null && emailVerifiedValue != null) {
                claims.claim(emailVerifiedClaimName, emailVerifiedValue);
            }
            if (givenName != null) claims.claim("given_name", givenName);
            if (familyName != null) claims.claim("family_name", familyName);
            if (issuedAt != null) claims.issueTime(Date.from(issuedAt));
            if (expiresAt != null) claims.expirationTime(Date.from(expiresAt));

            JWSHeader header =
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(signingKey.getKeyID())
                            .build();
            SignedJWT jwt = new SignedJWT(header, claims.build());
            jwt.sign(new RSASSASigner(signingKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign test ID token", e);
        }
    }

    public String unsignedIdToken(String subject, String email, String nonce, String audience, Instant now) {
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuer)
                        .subject(subject)
                        .audience(audience)
                        .claim("nonce", nonce)
                        .claim("email", email)
                        .claim("email_verified", true)
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(300)))
                        .build();
        return new PlainJWT(claims).serialize();
    }

    public String hmacIdToken(String subject, String email, String nonce, String audience, Instant now) {
        try {
            JWTClaimsSet claims =
                    new JWTClaimsSet.Builder()
                            .issuer(issuer)
                            .subject(subject)
                            .audience(audience)
                            .claim("nonce", nonce)
                            .claim("email", email)
                            .claim("email_verified", true)
                            .issueTime(Date.from(now))
                            .expirationTime(Date.from(now.plusSeconds(300)))
                            .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    public static RSAKey generateRsaKey(String kid) {
        try {
            return new RSAKeyGenerator(2048)
                    .keyID(kid)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
