package com.company.uaa.service.token.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.service.token.IssuerUriService;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccessTokenIssuerServiceImpl implements AccessTokenIssuerService {

    public static final JOSEObjectType ACCESS_TOKEN_TYPE = new JOSEObjectType("at+jwt");
    public static final String PLATFORM_CONSOLE_AUDIENCE = "uaa-console";

    private final SigningKeyService signingKeyService;
    private final IssuerUriService issuerUris;
    private final UaaProperties uaaProperties;
    private final Clock clock;

    /** Issues an access token for an end user or tenant manager within an app tenant. */
    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames) {

        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = clock.instant();
        Duration ttl = uaaProperties.getTokens().getAccessTokenTtl();
        Instant exp = now.plus(ttl);

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(ACCESS_TOKEN_TYPE)
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUris.forApp(app.getSlug()))
                        .subject(user.getId().toString())
                        .audience(client.getClientId())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(exp))
                        .jwtID(UUID.randomUUID().toString())
                        .claim("client_id", client.getClientId())
                        .claim("app_id", app.getId().toString())
                        .claim("tenant_id", tenant.getId().toString())
                        .claim("roles", roleNames != null ? new ArrayList<>(roleNames) : List.of())
                        .build();

        String token = signToken(header, claims, rsaKey);
        return new IssuedAccessToken(token, ttl.toSeconds());
    }

    /** Issues an access token for an App Manager on the platform console. */
    public IssuedAccessToken issueForAppManager(AppManager appManager) {
        RSAKey rsaKey = signingKeyService.getActiveSigningKey(null);
        Instant now = clock.instant();
        Duration ttl = uaaProperties.getTokens().getAccessTokenTtl();
        Instant exp = now.plus(ttl);

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(ACCESS_TOKEN_TYPE)
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUris.forPlatform())
                        .subject(appManager.getId().toString())
                        .audience(PLATFORM_CONSOLE_AUDIENCE)
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(exp))
                        .jwtID(UUID.randomUUID().toString())
                        .build();

        String token = signToken(header, claims, rsaKey);
        return new IssuedAccessToken(token, ttl.toSeconds());
    }

    private String signToken(JWSHeader header, JWTClaimsSet claims, RSAKey rsaKey) {
        try {
            SignedJWT signedJWT = new SignedJWT(header, claims);
            JWSSigner signer = new RSASSASigner(rsaKey.toRSAPrivateKey());
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign access token", e);
        }
    }
}
