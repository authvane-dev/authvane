package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.SigningKeyService;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class IdTokenTest {

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-06-01T12:00:00Z"));
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private SigningKeyService signingKeyService;
    @Autowired private AuthvaneProperties authvaneProperties;
    @Autowired private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.parse("2026-06-01T12:00:00Z"));
    }

    private final ObjectMapper objectMapper = new ObjectMapper();

    private record Fixture(App app, Tenant tenant, Client client, User user, String rawPassword) {}

    private Fixture createFixture() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("oidc-id-" + UUID.randomUUID())
                                .name("OIDC ID App")
                                .status(AppStatus.ACTIVE)
                                .build());
        signingKeyService.createActiveKey(app.getId());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("tenant-" + UUID.randomUUID())
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("web-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Web Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        String rawPassword = "Password123!";
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("Ada")
                                .lastName("Lovelace")
                                .passwordHash(passwordService.hash(rawPassword))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        return new Fixture(app, tenant, client, user, rawPassword);
    }

    @Test
    void passwordGrantWithOpenidEmailProfileAndNonceIssuesValidIdTokenAndScopedAccessToken()
            throws Exception {
        Fixture f = createFixture();
        RSAKey activeKey = signingKeyService.getActiveSigningKey(f.app.getId());

        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                "profile email openid",
                                "nonce",
                                "nonce-abc-123"));

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email profile"))
                        .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        SignedJWT idJwt = SignedJWT.parse(json.get("idToken").asText());
        assertThat(idJwt.verify(new RSASSAVerifier(activeKey.toRSAPublicKey()))).isTrue();
        assertThat(idJwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(idJwt.getHeader().getKeyID()).isEqualTo(activeKey.getKeyID());
        assertThat(idJwt.getHeader().getType().getType()).isEqualTo("JWT");

        JWTClaimsSet idClaims = idJwt.getJWTClaimsSet();
        String expectedIssuer =
                authvaneProperties.getPublicBaseUrl().replaceAll("/+$", "") + "/" + f.app.getSlug();
        assertThat(idClaims.getIssuer()).isEqualTo(expectedIssuer);
        assertThat(idClaims.getSubject()).isEqualTo(f.user.getId().toString());
        assertThat(idClaims.getAudience()).containsExactly(f.client.getClientId());
        assertThat(idClaims.getIssueTime()).isNotNull();
        assertThat(idClaims.getExpirationTime())
                .isEqualTo(
                        idClaims.getIssueTime()
                                .toInstant()
                                .plus(authvaneProperties.getTokens().getIdTokenTtl()));
        assertThat(idClaims.getLongClaim("auth_time")).isNotNull();
        assertThat(idClaims.getStringClaim("tenant_id")).isEqualTo(f.tenant.getId().toString());
        assertThat(idClaims.getStringClaim("nonce")).isEqualTo("nonce-abc-123");
        assertThat(idClaims.getStringClaim("email")).isEqualTo(f.user.getEmail());
        assertThat(idClaims.getBooleanClaim("email_verified")).isTrue();
        assertThat(idClaims.getStringClaim("name")).isEqualTo("Ada Lovelace");
        assertThat(idClaims.getStringClaim("given_name")).isEqualTo("Ada");
        assertThat(idClaims.getStringClaim("family_name")).isEqualTo("Lovelace");

        SignedJWT accessJwt = SignedJWT.parse(json.get("accessToken").asText());
        assertThat(accessJwt.getHeader().getType().getType()).isEqualTo("at+jwt");
        assertThat(accessJwt.getJWTClaimsSet().getStringClaim("scope"))
                .isEqualTo("openid email profile");
    }

    @Test
    void passwordGrantWithoutScopeOmitsIdTokenAndScopeClaim() throws Exception {
        Fixture f = createFixture();

        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword));

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.idToken").doesNotExist())
                        .andExpect(jsonPath("$.scope").doesNotExist())
                        .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        SignedJWT accessJwt = SignedJWT.parse(json.get("accessToken").asText());
        assertThat(accessJwt.getJWTClaimsSet().getClaims()).doesNotContainKey("scope");
    }

    @Test
    void invalidScopeReturns400InvalidScope() throws Exception {
        Fixture f = createFixture();

        for (String invalidScope :
                new String[] {"email", "openid phone", "openid" + " ".repeat(200)}) {
            String body =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "grantType",
                                    "password",
                                    "clientId",
                                    f.client.getClientId(),
                                    "email",
                                    f.user.getEmail(),
                                    "password",
                                    f.rawPassword,
                                    "scope",
                                    invalidScope));

            mockMvc.perform(
                            post("/v1/" + f.app.getSlug() + "/auth/token")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_scope"));
        }
    }

    @Test
    void idTokenIsRejectedWith401ByAccountAndManagementApis() throws Exception {
        Fixture f = createFixture();

        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                "openid"));

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andReturn();

        String idToken =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .get("idToken")
                        .asText();

        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/mfa")
                                .header("Authorization", "Bearer " + idToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + idToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshGrantReissuesIdTokenWithStableAuthTimeAndWithoutNonce() throws Exception {
        Fixture f = createFixture();

        String loginBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                "openid email profile",
                                "nonce",
                                "initial-nonce"));

        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody))
                        .andExpect(status().isOk())
                        .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        SignedJWT initialIdJwt = SignedJWT.parse(loginJson.get("idToken").asText());
        Long initialAuthTime = initialIdJwt.getJWTClaimsSet().getLongClaim("auth_time");
        assertThat(initialIdJwt.getJWTClaimsSet().getStringClaim("nonce"))
                .isEqualTo("initial-nonce");

        // First refresh after 5 minutes
        clock.advance(Duration.ofMinutes(5));
        String refresh1Body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType", "refresh_token",
                                "clientId", f.client.getClientId(),
                                "refreshToken", loginJson.get("refreshToken").asText()));

        MvcResult refresh1Result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(refresh1Body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email profile"))
                        .andReturn();

        JsonNode refresh1Json =
                objectMapper.readTree(refresh1Result.getResponse().getContentAsString());
        SignedJWT refresh1IdJwt = SignedJWT.parse(refresh1Json.get("idToken").asText());
        assertThat(refresh1IdJwt.getJWTClaimsSet().getLongClaim("auth_time"))
                .isEqualTo(initialAuthTime);
        assertThat(refresh1IdJwt.getJWTClaimsSet().getClaims()).doesNotContainKey("nonce");
        assertThat(refresh1IdJwt.getJWTClaimsSet().getIssueTime())
                .isAfter(initialIdJwt.getJWTClaimsSet().getIssueTime());
        assertThat(refresh1IdJwt.getJWTClaimsSet().getStringClaim("email"))
                .isEqualTo(f.user.getEmail());

        SignedJWT refresh1AccessJwt = SignedJWT.parse(refresh1Json.get("accessToken").asText());
        assertThat(refresh1AccessJwt.getJWTClaimsSet().getStringClaim("scope"))
                .isEqualTo("openid email profile");

        // Second refresh after 1 hour
        clock.advance(Duration.ofHours(1));
        String refresh2Body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType", "refresh_token",
                                "clientId", f.client.getClientId(),
                                "refreshToken", refresh1Json.get("refreshToken").asText()));

        MvcResult refresh2Result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(refresh2Body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email profile"))
                        .andReturn();

        JsonNode refresh2Json =
                objectMapper.readTree(refresh2Result.getResponse().getContentAsString());
        SignedJWT refresh2IdJwt = SignedJWT.parse(refresh2Json.get("idToken").asText());
        assertThat(refresh2IdJwt.getJWTClaimsSet().getLongClaim("auth_time"))
                .isEqualTo(initialAuthTime);
        assertThat(refresh2IdJwt.getJWTClaimsSet().getClaims()).doesNotContainKey("nonce");
    }

    @Test
    void refreshGrantWithoutScopeRemainsUnchanged() throws Exception {
        Fixture f = createFixture();

        String loginBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword));

        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody))
                        .andExpect(status().isOk())
                        .andReturn();

        String refreshToken =
                objectMapper
                        .readTree(loginResult.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        clock.advance(Duration.ofMinutes(5));
        String refreshBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "refresh_token",
                                "clientId",
                                f.client.getClientId(),
                                "refreshToken",
                                refreshToken));

        MvcResult refreshResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(refreshBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").doesNotExist())
                        .andExpect(jsonPath("$.scope").doesNotExist())
                        .andReturn();

        JsonNode refreshJson =
                objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        SignedJWT accessJwt = SignedJWT.parse(refreshJson.get("accessToken").asText());
        assertThat(accessJwt.getJWTClaimsSet().getClaims()).doesNotContainKey("scope");
    }
}
