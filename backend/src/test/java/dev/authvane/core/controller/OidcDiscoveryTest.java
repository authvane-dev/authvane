package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.AccessTokenIssuerService;
import dev.authvane.core.service.SigningKeyService;
import dev.authvane.core.support.PostgresContainerConfig;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfig.class)
@AutoConfigureMockMvc
class OidcDiscoveryTest {

    @LocalServerPort private int port;

    @Autowired private MockMvc mockMvc;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SigningKeyService signingKeyService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;
    @Autowired private AuthvaneProperties authvaneProperties;

    @Test
    void returnsSpecCompliantDiscoveryDocumentWithCacheControlAndCors() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("oidc-disc-" + UUID.randomUUID())
                                .name("OIDC Discovery App")
                                .status(AppStatus.ACTIVE)
                                .build());

        String baseUrl = authvaneProperties.getPublicBaseUrl().replaceAll("/+$", "");
        String expectedIssuer = baseUrl + "/" + app.getSlug();

        mockMvc.perform(
                        get("/" + app.getSlug() + "/.well-known/openid-configuration")
                                .header("Origin", "https://external.example.com")
                                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(header().string("Cache-Control", containsString("max-age=3600")))
                .andExpect(
                        header().string(
                                        "Access-Control-Allow-Origin",
                                        "https://external.example.com"))
                .andExpect(jsonPath("$.issuer").value(expectedIssuer))
                .andExpect(jsonPath("$.jwks_uri").value(expectedIssuer + "/.well-known/jwks.json"))
                .andExpect(
                        jsonPath("$.userinfo_endpoint")
                                .value(baseUrl + "/v1/" + app.getSlug() + "/account/userinfo"))
                .andExpect(
                        jsonPath("$.token_endpoint")
                                .value(baseUrl + "/v1/" + app.getSlug() + "/auth/token"))
                .andExpect(jsonPath("$.scopes_supported", contains("openid", "email", "profile")))
                .andExpect(
                        jsonPath(
                                "$.claims_supported",
                                contains(
                                        "sub",
                                        "iss",
                                        "aud",
                                        "exp",
                                        "iat",
                                        "auth_time",
                                        "nonce",
                                        "tenant_id",
                                        "email",
                                        "email_verified",
                                        "name",
                                        "given_name",
                                        "family_name")))
                .andExpect(jsonPath("$.subject_types_supported", contains("public")))
                .andExpect(jsonPath("$.id_token_signing_alg_values_supported", contains("RS256")))
                .andExpect(jsonPath("$.authorization_endpoint").doesNotExist())
                .andExpect(jsonPath("$.response_types_supported").doesNotExist());

        mockMvc.perform(
                        options("/" + app.getSlug() + "/.well-known/openid-configuration")
                                .header("Origin", "https://external.example.com")
                                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(
                        header().string(
                                        "Access-Control-Allow-Origin",
                                        "https://external.example.com"));
    }

    @Test
    void returns404ForUnknownDisabledOrPlatformSlug() throws Exception {
        mockMvc.perform(get("/non-existent-oidc-app/.well-known/openid-configuration"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/platform/.well-known/openid-configuration"))
                .andExpect(status().isNotFound());

        App disabledApp =
                appRepository.save(
                        App.builder()
                                .slug("oidc-disabled-" + UUID.randomUUID())
                                .name("Disabled App")
                                .status(AppStatus.DISABLED)
                                .build());

        mockMvc.perform(get("/" + disabledApp.getSlug() + "/.well-known/openid-configuration"))
                .andExpect(status().isNotFound());
    }

    @Test
    void springJwtDecodersAndNimbusVerifyRealAccessTokenUsingDiscovery() throws Exception {
        String previousBaseUrl = authvaneProperties.getPublicBaseUrl();
        authvaneProperties.setPublicBaseUrl("http://localhost:" + port);
        try {
            App app =
                    appRepository.save(
                            App.builder()
                                    .slug("oidc-live-" + UUID.randomUUID())
                                    .name("OIDC Live App")
                                    .status(AppStatus.ACTIVE)
                                    .build());
            signingKeyService.createActiveKey(app.getId());

            Tenant tenant =
                    tenantRepository.save(
                            Tenant.builder()
                                    .app(app)
                                    .slug("t-" + UUID.randomUUID())
                                    .name("Tenant")
                                    .status(TenantStatus.ACTIVE)
                                    .build());

            Client client =
                    clientRepository.save(
                            Client.builder()
                                    .app(app)
                                    .clientId("client-" + UUID.randomUUID())
                                    .clientType(ClientType.PUBLIC)
                                    .name("Client")
                                    .status(ClientStatus.ACTIVE)
                                    .build());

            User user =
                    userRepository.save(
                            User.builder()
                                    .app(app)
                                    .tenant(tenant)
                                    .email("oidc-live-" + UUID.randomUUID() + "@example.com")
                                    .passwordHash("argon2id$dummy")
                                    .status(UserStatus.ACTIVE)
                                    .build());

            String accessToken =
                    accessTokenIssuerService
                            .issueForUser(user, app, tenant, client, List.of("user"))
                            .tokenValue();

            String issuer = "http://localhost:" + port + "/" + app.getSlug();

            // 1. Verify with Spring Security JwtDecoders.fromIssuerLocation (with at+jwt validator)
            NimbusJwtDecoder springDecoder = JwtDecoders.fromIssuerLocation(issuer);
            springDecoder.setJwtValidator(
                    new DelegatingOAuth2TokenValidator<>(
                            new JwtIssuerValidator(issuer),
                            new JwtTypeValidator("at+jwt"),
                            new JwtTimestampValidator()));
            Jwt decoded = springDecoder.decode(accessToken);
            assertThat(decoded.getSubject()).isEqualTo(user.getId().toString());
            assertThat(decoded.getIssuer().toString()).isEqualTo(issuer);

            // 2. Verify with Nimbus JWKSourceBuilder using jwks_uri from discovery
            JWKSource<SecurityContext> jwkSource =
                    JWKSourceBuilder.create(URI.create(issuer + "/.well-known/jwks.json").toURL())
                            .build();
            ConfigurableJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
            processor.setJWSTypeVerifier(
                    new DefaultJOSEObjectTypeVerifier<>(
                            AccessTokenIssuerService.ACCESS_TOKEN_TYPE));
            processor.setJWSKeySelector(
                    new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource));
            JWTClaimsSet claims = processor.process(accessToken, null);
            assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
            assertThat(claims.getIssuer()).isEqualTo(issuer);
        } finally {
            authvaneProperties.setPublicBaseUrl(previousBaseUrl);
        }
    }
}
