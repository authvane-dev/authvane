package dev.authvane.core.config.security;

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
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.service.IssuerUriService;
import dev.authvane.core.service.SigningKeyService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.stereotype.Component;

/**
 * Resolves an AuthenticationManager for {@code /v1/{appSlug}/account/**} requests. Accepts access
 * tokens issued by the app in the request path for any active client of that app.
 */
@Component
@RequiredArgsConstructor
public class AppUserTokenAuthenticationManagerResolver
        implements AuthenticationManagerResolver<HttpServletRequest> {

    private static final Pattern ACCOUNT_PATH = Pattern.compile("^/v1/([^/]+)/account(?:/.*)?$");

    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final SigningKeyService signingKeyService;
    private final IssuerUriService issuerUris;
    private final AuthvaneJwtAuthenticationConverter jwtAuthenticationConverter;

    private final Cache<UUID, JwtDecoder> decoderCache =
            Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(5)).maximumSize(500).build();

    @Override
    public AuthenticationManager resolve(HttpServletRequest request) {
        String path = request.getRequestURI();
        Matcher matcher = path != null ? ACCOUNT_PATH.matcher(path) : null;
        if (matcher == null || !matcher.matches()) {
            return authentication -> {
                throw new InvalidBearerTokenException("Invalid account endpoint path");
            };
        }

        String appSlug = matcher.group(1);
        Optional<App> appOpt = appRepository.findBySlug(appSlug);
        if (appOpt.isEmpty() || appOpt.get().getStatus() != AppStatus.ACTIVE) {
            return authentication -> {
                throw new InvalidBearerTokenException("Application not found or inactive");
            };
        }

        App app = appOpt.get();
        JwtDecoder decoder =
                decoderCache.get(app.getId(), id -> buildAppUserDecoder(app.getId(), appSlug));
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
        provider.setJwtAuthenticationConverter(jwtAuthenticationConverter);
        return provider::authenticate;
    }

    private JwtDecoder buildAppUserDecoder(UUID appId, String appSlug) {
        ConfigurableJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();
        jwtProcessor.setJWSTypeVerifier(
                new DefaultJOSEObjectTypeVerifier<>(new JOSEObjectType("at+jwt")));

        JWKSource<SecurityContext> jwkSource =
                (jwkSelector, context) -> {
                    List<JWK> selected =
                            jwkSelector.select(
                                    new JWKSet(
                                            new ArrayList<JWK>(
                                                    signingKeyService.getPublishedKeys(appId))));
                    if (!selected.isEmpty()) {
                        return selected;
                    }
                    return jwkSelector.select(
                            new JWKSet(
                                    new ArrayList<JWK>(
                                            signingKeyService.reloadPublishedKeys(appId))));
                };

        JWSKeySelector<SecurityContext> keySelector =
                new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource);
        jwtProcessor.setJWSKeySelector(keySelector);

        NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);

        OAuth2TokenValidator<Jwt> withIssuer = new JwtIssuerValidator(issuerUris.forApp(appSlug));
        OAuth2TokenValidator<Jwt> withType = new JwtTypeValidator("at+jwt");
        OAuth2TokenValidator<Jwt> withTimestamp = new JwtTimestampValidator(Duration.ofSeconds(60));
        OAuth2TokenValidator<Jwt> withExp = new JwtClaimValidator<Instant>("exp", Objects::nonNull);
        OAuth2TokenValidator<Jwt> withActiveClientAndAudience =
                jwt -> validateClientAndAudience(appId, jwt);

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        withIssuer, withType, withTimestamp, withExp, withActiveClientAndAudience));
        return decoder;
    }

    private OAuth2TokenValidatorResult validateClientAndAudience(UUID appId, Jwt jwt) {
        String clientId = jwt.getClaimAsString("client_id");
        List<String> audience = jwt.getAudience();
        if (clientId == null
                || clientId.isBlank()
                || audience == null
                || !audience.contains(clientId)) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token", "Token audience does not match client_id", null));
        }

        Optional<Client> clientOpt = clientRepository.findByAppIdAndClientId(appId, clientId);
        if (clientOpt.isEmpty() || clientOpt.get().getStatus() != ClientStatus.ACTIVE) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token", "Client is not active for this application", null));
        }

        return OAuth2TokenValidatorResult.success();
    }
}
