package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.KeyEncryptionService;
import dev.authvane.core.service.SecureTokenService;
import dev.authvane.core.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class FederatedIdTokenTest {

    private static final String REDIRECT_URI = "https://spa.example.com/auth/callback";
    private static final String ORIGIN = "https://spa.example.com";
    private static final String CODE_VERIFIER =
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk-fed-oidc-verifier";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private FederatedLoginAttemptRepository attemptRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private SecureTokenService secureTokenService;

    private App app;
    private Tenant tenant;
    private Client client;
    private IdentityProvider provider;
    private User user;

    @BeforeEach
    void setUp() {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-fed-oidc-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Fed")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Fed OIDC App",
                        "fed-oidc-" + UUID.randomUUID().toString().substring(0, 8));

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("acme-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Acme")
                                .status(TenantStatus.ACTIVE)
                                .build());

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("spa-" + UUID.randomUUID().toString().substring(0, 8))
                                .clientType(ClientType.PUBLIC)
                                .name("SPA Client")
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of(ORIGIN))
                                .allowedRedirectUris(List.of(REDIRECT_URI))
                                .build());

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        "google-secret".getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + app.getId() + ":google");

        provider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer("https://accounts.google.com")
                                .authorizationEndpoint(
                                        "https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                                .clientId("google-client")
                                .clientSecretEncrypted(encryptedSecret)
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());

        user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("fed-user-" + UUID.randomUUID() + "@example.com")
                                .firstName("Grace")
                                .lastName("Hopper")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());
    }

    private String createAuthenticatedAttempt() throws Exception {
        String rawCode = "auth-code-" + UUID.randomUUID();
        String challenge =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(
                                MessageDigest.getInstance("SHA-256")
                                        .digest(CODE_VERIFIER.getBytes(StandardCharsets.US_ASCII)));

        String encryptedVerifier =
                keyEncryptionService.encrypt(
                        "upstream-verifier".getBytes(StandardCharsets.UTF_8),
                        "federated-attempt:" + app.getId());

        attemptRepository.saveAndFlush(
                FederatedLoginAttempt.builder()
                        .app(app)
                        .identityProvider(provider)
                        .client(client)
                        .user(user)
                        .stateHash(secureTokenService.sha256Hex("state-" + UUID.randomUUID()))
                        .providerNonce("upstream-nonce")
                        .providerCodeVerifierEncrypted(encryptedVerifier)
                        .clientRedirectUri(REDIRECT_URI)
                        .clientState("client-state-123")
                        .clientCodeChallenge(challenge)
                        .status(FederatedLoginAttemptStatus.AUTHENTICATED)
                        .exchangeCodeHash(secureTokenService.sha256Hex(rawCode))
                        .exchangeExpiresAt(Instant.now().plusSeconds(120))
                        .expiresAt(Instant.now().plusSeconds(600))
                        .build());

        return rawCode;
    }

    @Test
    void authorizationCodeGrantWithScopeAndNonceIssuesIdToken() throws Exception {
        String rawCode = createAuthenticatedAttempt();

        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "authorization_code",
                                "clientId",
                                client.getClientId(),
                                "code",
                                rawCode,
                                "codeVerifier",
                                CODE_VERIFIER,
                                "redirectUri",
                                REDIRECT_URI,
                                "scope",
                                "openid email profile",
                                "nonce",
                                "fed-nonce-99"));

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + app.getSlug() + "/auth/token")
                                        .header("Origin", ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email profile"))
                        .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        SignedJWT idJwt = SignedJWT.parse(json.get("idToken").asText());
        JWTClaimsSet claims = idJwt.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.getStringClaim("nonce")).isEqualTo("fed-nonce-99");
        assertThat(claims.getStringClaim("email")).isEqualTo(user.getEmail());
        assertThat(claims.getBooleanClaim("email_verified")).isTrue();
        assertThat(claims.getStringClaim("name")).isEqualTo("Grace Hopper");
    }

    @Test
    void authorizationCodeGrantWithoutScopeOmitsIdTokenAndScope() throws Exception {
        String rawCode = createAuthenticatedAttempt();

        String body =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType", "authorization_code",
                                "clientId", client.getClientId(),
                                "code", rawCode,
                                "codeVerifier", CODE_VERIFIER,
                                "redirectUri", REDIRECT_URI));

        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .header("Origin", ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.idToken").doesNotExist())
                .andExpect(jsonPath("$.scope").doesNotExist());
    }
}
