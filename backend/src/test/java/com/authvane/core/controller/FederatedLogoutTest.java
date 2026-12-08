package com.authvane.core.controller;

import static org.hamcrest.Matchers.nullValue;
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
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.TestOidcProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class FederatedLogoutTest {

    private static final String REDIRECT_URI = "https://spa.example.com/auth/callback";
    private static final String POST_LOGOUT_URI = "https://spa.example.com/logged-out";
    private static final String ORIGIN = "https://spa.example.com";
    private static final String CODE_VERIFIER =
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk-logout-verifier";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private PasswordService passwordService;

    @MockitoBean private IdentityProviderHttpClient httpClient;

    private TestOidcProvider oidcProvider;
    private App app;
    private Tenant tenant;
    private Client client;
    private IdentityProvider oidcWithLogout;
    private IdentityProvider googleWithoutLogout;

    @BeforeEach
    void setUp() {
        oidcProvider = new TestOidcProvider("https://idp.logout.example.com");
        when(httpClient.fetchJwks(anyString())).thenAnswer(inv -> oidcProvider.getJwksJson());

        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-lo-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Logout")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Logout App",
                        "lo-app-" + UUID.randomUUID().toString().substring(0, 8));

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("acme-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Acme")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        Role memberRole =
                roleRepository.save(
                        Role.builder().app(app).tenant(tenant).name("MEMBER").build());
        tenant.setDefaultRole(memberRole);
        tenant = tenantRepository.save(tenant);

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("cl_lo_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Logout SPA")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of(ORIGIN))
                                .allowedRedirectUris(List.of(REDIRECT_URI, POST_LOGOUT_URI))
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        oidcWithLogout =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("keycloak")
                                .displayName("Keycloak")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer(oidcProvider.getIssuer())
                                .authorizationEndpoint("https://idp.logout.example.com/authorize")
                                .tokenEndpoint("https://idp.logout.example.com/token")
                                .jwksUri(
                                        "https://idp.logout.example.com/.well-known/jwks.json?k="
                                                + UUID.randomUUID())
                                .endSessionEndpoint("https://idp.logout.example.com/logout")
                                .clientId("rp-kc")
                                .clientSecretEncrypted(
                                        keyEncryptionService.encrypt(
                                                "kc-secret".getBytes(StandardCharsets.UTF_8),
                                                "identity-provider:" + app.getId() + ":keycloak"))
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());

        googleWithoutLogout =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.GOOGLE)
                                .issuer(oidcProvider.getIssuer())
                                .authorizationEndpoint("https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri(
                                        "https://idp.logout.example.com/.well-known/jwks.json?g="
                                                + UUID.randomUUID())
                                .endSessionEndpoint(null)
                                .clientId("rp-google")
                                .clientSecretEncrypted(
                                        keyEncryptionService.encrypt(
                                                "g-secret".getBytes(StandardCharsets.UTF_8),
                                                "identity-provider:" + app.getId() + ":google"))
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());
    }

    @Test
    @DisplayName(
            "Federated session whose provider has endSessionEndpoint gets providerLogoutUrl (even after refresh rotation)")
    void testFederatedLogoutReturnsProviderLogoutUrl() throws Exception {
        TokenResponse tokens = signInFederated(oidcWithLogout, "kc-secret", "kc-user@example.com");

        // Rotate refresh token once to verify identityProvider propagates across rotation
        MvcResult refreshRes =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "refresh_token",
                                                                "clientId", client.getClientId(),
                                                                "refreshToken",
                                                                        tokens.getRefreshToken()))))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse rotated =
                objectMapper.readValue(
                        refreshRes.getResponse().getContentAsString(), TokenResponse.class);

        MvcResult logoutRes =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/logout", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "clientId", client.getClientId(),
                                                                "refreshToken",
                                                                        rotated.getRefreshToken(),
                                                                "postLogoutRedirectUri",
                                                                        POST_LOGOUT_URI))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.providerLogoutUrl").isNotEmpty())
                        .andReturn();

        String providerLogoutUrl =
                objectMapper
                        .readTree(logoutRes.getResponse().getContentAsString())
                        .get("providerLogoutUrl")
                        .asText();
        assertTrue(providerLogoutUrl.startsWith("https://idp.logout.example.com/logout?"));
        Map<String, String> params =
                UriComponentsBuilder.fromUri(URI.create(providerLogoutUrl))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();
        assertEquals("rp-kc", params.get("client_id"));
        assertEquals(
                POST_LOGOUT_URI,
                java.net.URLDecoder.decode(
                        params.get("post_logout_redirect_uri"), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Google session and password session return 200 with null providerLogoutUrl")
    void testGoogleAndPasswordLogoutReturnNullProviderLogoutUrl() throws Exception {
        TokenResponse googleTokens =
                signInFederated(googleWithoutLogout, "g-secret", "g-user@example.com");

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/logout", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId", client.getClientId(),
                                                        "refreshToken",
                                                                googleTokens.getRefreshToken(),
                                                        "postLogoutRedirectUri",
                                                                POST_LOGOUT_URI))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerLogoutUrl", nullValue()));

        User pwUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("pw-lo@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .build());
        userRoleRepository.save(new UserRole(pwUser, tenant.getDefaultRole(), tenant));

        MvcResult pwLogin =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "password",
                                                                "clientId", client.getClientId(),
                                                                "email", "pw-lo@example.com",
                                                                "password", "Password123!"))))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse pwTokens =
                objectMapper.readValue(
                        pwLogin.getResponse().getContentAsString(), TokenResponse.class);

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/logout", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId", client.getClientId(),
                                                        "refreshToken",
                                                                pwTokens.getRefreshToken()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerLogoutUrl", nullValue()));
    }

    @Test
    @DisplayName(
            "Unregistered postLogoutRedirectUri returns 400 validation_failed and leaves session valid")
    void testInvalidPostLogoutRedirectUriKeepsSessionValid() throws Exception {
        TokenResponse tokens = signInFederated(oidcWithLogout, "kc-secret", "lo-bad@example.com");

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/logout", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId", client.getClientId(),
                                                        "refreshToken", tokens.getRefreshToken(),
                                                        "postLogoutRedirectUri",
                                                                "https://evil.example.com/out"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // Session stays valid and can refresh!
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", app.getSlug())
                                .header(HttpHeaders.ORIGIN, ORIGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType", "refresh_token",
                                                        "clientId", client.getClientId(),
                                                        "refreshToken", tokens.getRefreshToken()))))
                .andExpect(status().isOk());
    }

    private TokenResponse signInFederated(
            IdentityProvider idp, String rawSecret, String email) throws Exception {
        byte[] digest =
                MessageDigest.getInstance("SHA-256")
                        .digest(CODE_VERIFIER.getBytes(StandardCharsets.US_ASCII));
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);

        MvcResult authz =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                                app.getSlug(),
                                                idp.getAlias())
                                        .queryParam("client_id", client.getClientId())
                                        .queryParam("redirect_uri", REDIRECT_URI)
                                        .queryParam("code_challenge", challenge)
                                        .queryParam("code_challenge_method", "S256")
                                        .queryParam("state", "st-lo")
                                        .queryParam("tenant_slug", tenant.getSlug()))
                        .andExpect(status().isFound())
                        .andReturn();
        Map<String, String> authzParams =
                UriComponentsBuilder.fromUri(
                                URI.create(authz.getResponse().getHeader(HttpHeaders.LOCATION)))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();

        String idToken =
                oidcProvider.signIdToken(
                        "sub-" + UUID.randomUUID(),
                        email,
                        true,
                        authzParams.get("nonce"),
                        idp.getClientId(),
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        String provCode = "prov-" + UUID.randomUUID();
        when(httpClient.exchangeCode(
                        eq(idp.getTokenEndpoint()),
                        eq(provCode),
                        anyString(),
                        eq(idp.getClientId()),
                        eq(rawSecret),
                        anyString()))
                .thenReturn("{\"id_token\":\"" + idToken + "\"}");

        MvcResult cb =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/callback",
                                                app.getSlug(),
                                                idp.getAlias())
                                        .queryParam("code", provCode)
                                        .queryParam("state", authzParams.get("state")))
                        .andExpect(status().isFound())
                        .andReturn();
        String code =
                UriComponentsBuilder.fromUri(
                                URI.create(cb.getResponse().getHeader(HttpHeaders.LOCATION)))
                        .build()
                        .getQueryParams()
                        .getFirst("code");

        MvcResult tokenRes =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .header(HttpHeaders.ORIGIN, ORIGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "authorization_code",
                                                                "clientId", client.getClientId(),
                                                                "code", code,
                                                                "codeVerifier", CODE_VERIFIER,
                                                                "redirectUri", REDIRECT_URI))))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readValue(
                tokenRes.getResponse().getContentAsString(), TokenResponse.class);
    }
}
