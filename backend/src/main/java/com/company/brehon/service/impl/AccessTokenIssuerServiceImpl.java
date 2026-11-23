package com.company.brehon.service.impl;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.model.App;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.Client;
import com.company.brehon.model.Tenant;
import com.company.brehon.model.User;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.service.AccessTokenIssuerService;
import com.company.brehon.service.IssuedAccessToken;
import com.company.brehon.service.IssuerUriService;
import com.company.brehon.service.SigningKeyService;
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
    public static final String PLATFORM_CONSOLE_AUDIENCE = "brehon-console";

    private final SigningKeyService signingKeyService;
    private final IssuerUriService issuerUris;
    private final BrehonProperties brehonProperties;
    private final Clock clock;
    private final UserRoleRepository userRoleRepository;

    /** Issues an access token for an end user or tenant manager within an app tenant. */
    public IssuedAccessToken issueForUser(
            User user, App app, Tenant tenant, Client client, Collection<String> roleNames) {

        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = clock.instant();
        Duration ttl = brehonProperties.getTokens().getAccessTokenTtl();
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
                        .claim("role_ids", roleIdClaims(user.getId()))
                        .build();

        String token = signToken(header, claims, rsaKey);
        return new IssuedAccessToken(token, ttl.toSeconds());
    }

    private List<String> roleIdClaims(UUID userId) {
        return userRoleRepository.findRoleIdsByUserId(userId).stream()
                .map(UUID::toString)
                .sorted()
                .toList();
    }

    /** Issues an access token for an App Manager on the platform console. */
    public IssuedAccessToken issueForAppManager(AppManager appManager) {
        RSAKey rsaKey = signingKeyService.getActiveSigningKey(null);
        Instant now = clock.instant();
        Duration ttl = brehonProperties.getTokens().getAccessTokenTtl();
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
