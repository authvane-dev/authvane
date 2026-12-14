package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.model.App;
import com.authvane.core.model.Client;
import com.authvane.core.model.User;
import com.authvane.core.service.IdTokenIssuerService;
import com.authvane.core.service.IssuerUriService;
import com.authvane.core.service.OidcClaimsService;
import com.authvane.core.service.OidcScope;
import com.authvane.core.service.OidcSession;
import com.authvane.core.service.SigningKeyService;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IdTokenIssuerServiceImpl implements IdTokenIssuerService {

    private final SigningKeyService signingKeyService;
    private final OidcClaimsService oidcClaimsService;
    private final IssuerUriService issuerUriService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

    @Override
    public Optional<String> issue(User user, App app, Client client, OidcSession session) {
        if (session == null
                || session.scopes() == null
                || !session.scopes().contains(OidcScope.OPENID)) {
            return Optional.empty();
        }

        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = clock.instant();
        Instant exp = now.plus(authvaneProperties.getTokens().getIdTokenTtl());

        // typ is JWT, not at+jwt, so resource servers that check typ reject ID tokens
        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet.Builder claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUriService.forApp(app.getSlug()))
                        .subject(user.getId().toString())
                        .audience(client.getClientId())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(exp))
                        .claim("auth_time", session.authTime().getEpochSecond())
                        .claim("tenant_id", user.getTenant().getId().toString());

        session.nonce().filter(n -> !n.isBlank()).ifPresent(nonce -> claims.claim("nonce", nonce));
        oidcClaimsService.claimsFor(user, session.scopes()).forEach(claims::claim);

        try {
            SignedJWT signedJWT = new SignedJWT(header, claims.build());
            JWSSigner signer = new RSASSASigner(rsaKey.toRSAPrivateKey());
            signedJWT.sign(signer);
            return Optional.of(signedJWT.serialize());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign ID token", e);
        }
    }
}
