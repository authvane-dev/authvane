package com.company.uaa.config.security;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.client.ConsoleClients;
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuerUriService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class UaaJwtDecoders {

    private final SigningKeyService signingKeyService;
    private final AppRepository appRepository;
    private final IssuerUriService issuerUris;

    private final Cache<String, JwtDecoder> decoderCache =
            Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(5)).maximumSize(500).build();

    public JwtDecoder getDecoder(String issuerUri) {
        if (issuerUri == null || issuerUri.isBlank()) {
            return null;
        }

        return decoderCache.get(issuerUri, this::createDecoder);
    }

    private JwtDecoder createDecoder(String issuerUri) {
        String platformIssuer = issuerUris.forPlatform();

        if (platformIssuer.equals(issuerUri)) {
            return buildNimbusDecoder(
                    null, platformIssuer, AccessTokenIssuerService.PLATFORM_CONSOLE_AUDIENCE);
        }

        String appSlug = extractSlug(issuerUri);
        if (appSlug == null) {
            log.warn("Invalid issuer URI format: {}", issuerUri);
            return null;
        }

        Optional<App> appOpt = appRepository.findBySlug(appSlug);
        if (appOpt.isEmpty() || appOpt.get().getStatus() != AppStatus.ACTIVE) {
            log.warn("Issuer app not found or inactive: {}", appSlug);
            return null;
        }

        return buildNimbusDecoder(
                appOpt.get().getId(), issuerUris.forApp(appSlug), ConsoleClients.forApp(appSlug));
    }

    public String extractSlug(String issuerUri) {
        int lastSlash = issuerUri.lastIndexOf('/');
        if (lastSlash < 0 || lastSlash == issuerUri.length() - 1) {
            return null;
        }
        return issuerUri.substring(lastSlash + 1);
    }

    private JwtDecoder buildNimbusDecoder(
            UUID appIdOrNull, String expectedIssuer, String expectedAudience) {
        ConfigurableJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();

        // Enforce header typ: at+jwt
        jwtProcessor.setJWSTypeVerifier(
                new DefaultJOSEObjectTypeVerifier<>(new JOSEObjectType("at+jwt")));

        JWKSource<SecurityContext> jwkSource =
                (jwkSelector, context) -> {
                    List<JWK> selected =
                            jwkSelector.select(
                                    new JWKSet(
                                            new ArrayList<JWK>(
                                                    signingKeyService.getPublishedKeys(
                                                            appIdOrNull))));
                    if (!selected.isEmpty()) {
                        return selected;
                    }
                    return jwkSelector.select(
                            new JWKSet(
                                    new ArrayList<JWK>(
                                            signingKeyService.reloadPublishedKeys(appIdOrNull))));
                };

        JWSKeySelector<SecurityContext> keySelector =
                new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource);
        jwtProcessor.setJWSKeySelector(keySelector);

        NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);

        // Add standard Spring validators with 60s clock skew
        OAuth2TokenValidator<Jwt> withIssuer = new JwtIssuerValidator(expectedIssuer);
        OAuth2TokenValidator<Jwt> withType = new JwtTypeValidator("at+jwt");
        OAuth2TokenValidator<Jwt> withTimestamp = new JwtTimestampValidator(Duration.ofSeconds(60));
        OAuth2TokenValidator<Jwt> withExp = new JwtClaimValidator<Instant>("exp", Objects::nonNull);
        OAuth2TokenValidator<Jwt> withAudience =
                new JwtClaimValidator<List<String>>(
                        JwtClaimNames.AUD, aud -> aud != null && aud.contains(expectedAudience));

        OAuth2TokenValidator<Jwt> validator =
                new DelegatingOAuth2TokenValidator<>(
                        withIssuer, withType, withTimestamp, withExp, withAudience);
        decoder.setJwtValidator(validator);

        return decoder;
    }
}
