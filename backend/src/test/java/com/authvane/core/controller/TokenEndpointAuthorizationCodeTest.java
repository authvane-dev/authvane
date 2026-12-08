package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.TestOidcProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

@IntegrationTest
@AutoConfigureMockMvc
class TokenEndpointAuthorizationCodeTest {

    private static final String REDIRECT_URI = "https://spa.example.com/auth/callback";
    private static final String ORIGIN = "https://spa.example.com";
    private static final String CODE_VERIFIER =
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk-test-verifier";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private FederatedLoginAttemptRepository attemptRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private SecureTokenService secureTokenService;

    @MockitoBean private IdentityProviderHttpClient httpClient;

    private TestOidcProvider oidcProvider;
    private App app;
    private Tenant tenant;
    private Client publicClient;
    private Client otherClient;
    private IdentityProvider provider;

    @BeforeEach
    void setUp() {
        oidcProvider = new TestOidcProvider("https://idp.token.example.com");
        when(httpClient.fetchJwks(anyString())).thenAnswer(inv -> oidcProvider.getJwksJson());

        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-tok-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Token")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Token AuthCode App",
                        "tok-code-" + UUID.randomUUID().toString().substring(0, 8));

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("acme-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Acme")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        Role defaultRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("MEMBER")
                                .description("Member role")
                                .build());
        tenant.setDefaultRole(defaultRole);
        tenant = tenantRepository.save(tenant);

        publicClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("cl_spa_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("SPA Client")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of(ORIGIN))
                                .allowedRedirectUris(List.of(REDIRECT_URI))
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        otherClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("cl_other_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Other SPA")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of(ORIGIN))
                                .allowedRedirectUris(List.of(REDIRECT_URI))
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        "tok-provider-secret".getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + app.getId() + ":corp-oidc");

        provider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("corp-oidc")
                                .displayName("Corp OIDC")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer(oidcProvider.getIssuer())
                                .authorizationEndpoint("https://idp.token.example.com/authorize")
                                .tokenEndpoint("https://idp.token.example.com/token")
                                .jwksUri(
                                        "https://idp.token.example.com/.well-known/jwks.json?k="
                                                + UUID.randomUUID())
                                .clientId("rp-token-client")
                                .clientSecretEncrypted(encryptedSecret)
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());
    }

    @Test
    @DisplayName(
            "Full authorize -> callback -> authorization_code grant issues valid JWT, supports refresh, and audits LOGIN_SUCCEEDED with provider alias")
    void testFullFlowIssuesTokensAndAuditsMethod() throws Exception {
        String code = obtainExchangeCode("tok-user@example.com");

        MvcResult tokenRes =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "authorization_code",
                                                                "clientId",
                                                                        publicClient.getClientId(),
                                                                "code", code,
                                                                "codeVerifier", CODE_VERIFIER,
                                                                "redirectUri", REDIRECT_URI))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andReturn();

        TokenResponse tokens =
                objectMapper.readValue(
                        tokenRes.getResponse().getContentAsString(), TokenResponse.class);

        SignedJWT jwt = SignedJWT.parse(tokens.getAccessToken());
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertNotNull(claims.getSubject());
        assertEquals(tenant.getId().toString(), claims.getStringClaim("tenant_id"));
        assertTrue(claims.getIssuer().endsWith("/" + app.getSlug()));
        assertEquals(List.of("MEMBER"), claims.getStringListClaim("roles"));

        // Refresh token works
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType", "refresh_token",
                                                        "clientId", publicClient.getClientId(),
                                                        "refreshToken", tokens.getRefreshToken()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        List<AuditEvent> events = auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId());
        AuditEvent loginEvent =
                events.stream()
                        .filter(
                                e ->
                                        AuditEventType.LOGIN_SUCCEEDED
                                                .name()
                                                .equals(e.getEventType()))
                        .findFirst()
                        .orElseThrow();
        assertEquals("corp-oidc", loginEvent.getDetails().get("method"));
    }

    @Test
    @DisplayName(
            "Wrong verifier, wrong redirectUri, wrong clientId, and expired code each return 401 invalid_grant")
    void testInvalidAuthorizationCodeRejections() throws Exception {
        String codeWrongVerifier = obtainExchangeCode("badv@example.com");
        assertInvalidGrant(
                publicClient.getClientId(), codeWrongVerifier, "wrong-verifier-value", REDIRECT_URI);

        String codeWrongRedirect = obtainExchangeCode("badr@example.com");
        assertInvalidGrant(
                publicClient.getClientId(),
                codeWrongRedirect,
                CODE_VERIFIER,
                "https://spa.example.com/other");

        String codeWrongClient = obtainExchangeCode("badc@example.com");
        assertInvalidGrant(
                otherClient.getClientId(), codeWrongClient, CODE_VERIFIER, REDIRECT_URI);

        String expiredCode = obtainExchangeCode("expc@example.com");
        FederatedLoginAttempt attempt =
                attemptRepository
                        .findAll()
                        .stream()
                        .filter(
                                a ->
                                        secureTokenService
                                                .sha256Hex(expiredCode)
                                                .equals(a.getExchangeCodeHash()))
                        .findFirst()
                        .orElseThrow();
        attempt.setExchangeExpiresAt(Instant.now().minusSeconds(5));
        attemptRepository.save(attempt);
        assertInvalidGrant(publicClient.getClientId(), expiredCode, CODE_VERIFIER, REDIRECT_URI);
    }

    @Test
    @DisplayName(
            "Reusing an authorization code returns invalid_grant and revokes the issued session family")
    void testAuthorizationCodeReuseRevokesSessionFamily() throws Exception {
        String code = obtainExchangeCode("reuse@example.com");

        MvcResult first =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "authorization_code",
                                                                "clientId",
                                                                        publicClient.getClientId(),
                                                                "code", code,
                                                                "codeVerifier", CODE_VERIFIER,
                                                                "redirectUri", REDIRECT_URI))))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse tokens =
                objectMapper.readValue(
                        first.getResponse().getContentAsString(), TokenResponse.class);

        // Reuse the same code -> 401 invalid_grant
        assertInvalidGrant(publicClient.getClientId(), code, CODE_VERIFIER, REDIRECT_URI);

        // Refresh token from first redemption must now be revoked -> 401 invalid_grant
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType", "refresh_token",
                                                        "clientId", publicClient.getClientId(),
                                                        "refreshToken", tokens.getRefreshToken()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    private void assertInvalidGrant(
            String clientId, String code, String verifier, String redirectUri) throws Exception {
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType", "authorization_code",
                                                        "clientId", clientId,
                                                        "code", code,
                                                        "codeVerifier", verifier,
                                                        "redirectUri", redirectUri))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    private String obtainExchangeCode(String email) throws Exception {
        byte[] digest =
                MessageDigest.getInstance("SHA-256")
                        .digest(CODE_VERIFIER.getBytes(StandardCharsets.US_ASCII));
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        String clientState = "st-" + UUID.randomUUID();

        MvcResult authzRes =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                                app.getSlug(),
                                                "corp-oidc")
                                        .queryParam("client_id", publicClient.getClientId())
                                        .queryParam("redirect_uri", REDIRECT_URI)
                                        .queryParam("code_challenge", challenge)
                                        .queryParam("code_challenge_method", "S256")
                                        .queryParam("state", clientState)
                                        .queryParam("tenant_slug", tenant.getSlug()))
                        .andExpect(status().isFound())
                        .andReturn();

        Map<String, String> authzParams =
                UriComponentsBuilder.fromUri(
                                URI.create(authzRes.getResponse().getHeader(HttpHeaders.LOCATION)))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();

        String idToken =
                oidcProvider.signIdToken(
                        "sub-" + UUID.randomUUID(),
                        email,
                        true,
                        authzParams.get("nonce"),
                        "rp-token-client",
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        String provCode = "prov-" + UUID.randomUUID();
        when(httpClient.exchangeCode(
                        eq(provider.getTokenEndpoint()),
                        eq(provCode),
                        anyString(),
                        eq("rp-token-client"),
                        eq("tok-provider-secret"),
                        anyString()))
                .thenReturn("{\"id_token\":\"" + idToken + "\"}");

        MvcResult cbRes =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/callback",
                                                app.getSlug(),
                                                "corp-oidc")
                                        .queryParam("code", provCode)
                                        .queryParam("state", authzParams.get("state")))
                        .andExpect(status().isFound())
                        .andReturn();

        Map<String, String> cbParams =
                UriComponentsBuilder.fromUri(
                                URI.create(cbRes.getResponse().getHeader(HttpHeaders.LOCATION)))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();
        assertEquals(clientState, cbParams.get("state"));
        assertNotNull(cbParams.get("code"));
        return cbParams.get("code");
    }
}
