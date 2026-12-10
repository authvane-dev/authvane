package com.authvane.core.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IdentityProviderCommunicationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.TestOidcProvider;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

@IntegrationTest
@AutoConfigureMockMvc
class FederatedCallbackTest {

    private static final String REDIRECT_URI = "https://client.example.com/auth/callback";
    private static final String CLIENT_CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
    private static final String TEST_SECRET = "callback-test-client-secret-value";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private FederatedLoginAttemptRepository attemptRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private SecureTokenService secureTokenService;
    @Autowired private PasswordService passwordService;

    @MockitoBean private IdentityProviderHttpClient httpClient;

    private TestOidcProvider oidcProvider;
    private App app;
    private Tenant tenant;
    private Client client;
    private IdentityProvider provider;

    @BeforeEach
    void setUp() {
        oidcProvider = new TestOidcProvider("https://idp.callback.example.com");
        when(httpClient.fetchJwks(anyString())).thenAnswer(inv -> oidcProvider.getJwksJson());

        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-cb-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Cb")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Callback App",
                        "cb-app-" + UUID.randomUUID().toString().substring(0, 8));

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
                                .name("USER")
                                .description("User role")
                                .build());
        tenant.setDefaultRole(defaultRole);
        tenant = tenantRepository.save(tenant);

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("cl_cb_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Callback SPA")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of("https://client.example.com"))
                                .allowedRedirectUris(List.of(REDIRECT_URI))
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        TEST_SECRET.getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + app.getId() + ":corp-oidc");

        provider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("corp-oidc")
                                .displayName("Corp OIDC")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer(oidcProvider.getIssuer())
                                .authorizationEndpoint("https://idp.callback.example.com/authorize")
                                .tokenEndpoint("https://idp.callback.example.com/token")
                                .jwksUri(
                                        "https://idp.callback.example.com/.well-known/jwks.json"
                                                + "?k="
                                                + UUID.randomUUID())
                                .clientId("rp-client-id")
                                .clientSecretEncrypted(encryptedSecret)
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());
    }

    @Test
    @DisplayName(
            "Successful callback exchanges code, verifies ID token, stores hashed 60s code, and redirects with Referrer-Policy and Cache-Control")
    void testSuccessfulCallbackAndReplayProtection() throws Exception {
        AuthorizedAttempt authorized = startAuthorize("client-state-ok", tenant.getSlug());

        String idToken =
                oidcProvider.signIdToken(
                        "sub-cb-1",
                        "cb-user@example.com",
                        true,
                        authorized.nonce(),
                        "rp-client-id",
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        when(httpClient.exchangeCode(
                        eq(provider.getTokenEndpoint()),
                        eq("provider-code-123"),
                        anyString(),
                        eq("rp-client-id"),
                        eq(TEST_SECRET),
                        anyString()))
                .thenReturn(idToken);

        MvcResult res =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/callback",
                                                app.getSlug(),
                                                "corp-oidc")
                                        .queryParam("code", "provider-code-123")
                                        .queryParam("state", authorized.internalState()))
                        .andExpect(status().isFound())
                        .andExpect(
                                header().string(
                                                HttpHeaders.CACHE_CONTROL,
                                                containsString("no-store")))
                        .andExpect(header().string("Referrer-Policy", "no-referrer"))
                        .andReturn();

        String location = res.getResponse().getHeader(HttpHeaders.LOCATION);
        assertNotNull(location);
        assertTrue(location.startsWith(REDIRECT_URI + "?"));
        Map<String, String> params =
                UriComponentsBuilder.fromUri(URI.create(location))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();
        assertNotNull(params.get("code"));
        assertEquals("client-state-ok", params.get("state"));

        FederatedLoginAttempt updated =
                attemptRepository.findById(authorized.attemptId()).orElseThrow();
        assertEquals(FederatedLoginAttemptStatus.AUTHENTICATED, updated.getStatus());
        assertEquals(
                secureTokenService.sha256Hex(params.get("code")), updated.getExchangeCodeHash());
        assertNotNull(updated.getExchangeExpiresAt());
        assertNotNull(updated.getUser());

        // Second callback with the same state -> rejected 400 and provider called only once
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/callback",
                                        app.getSlug(),
                                        "corp-oidc")
                                .queryParam("code", "provider-code-123")
                                .queryParam("state", authorized.internalState()))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        verify(httpClient, times(1))
                .exchangeCode(
                        eq(provider.getTokenEndpoint()),
                        eq("provider-code-123"),
                        anyString(),
                        eq("rp-client-id"),
                        eq(TEST_SECRET),
                        anyString());
    }

    @Test
    @DisplayName("Unknown state, mismatched alias, and expired attempt return 400 without redirect")
    void testInvalidCallbackStateAliasOrExpiredReturns400() throws Exception {
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/callback",
                                        app.getSlug(),
                                        "corp-oidc")
                                .queryParam("code", "abc")
                                .queryParam("state", "unknown-state-xyz"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        AuthorizedAttempt wrongAlias = startAuthorize("st-wrong-alias", tenant.getSlug());
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/callback",
                                        app.getSlug(),
                                        "google")
                                .queryParam("code", "abc")
                                .queryParam("state", wrongAlias.internalState()))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        AuthorizedAttempt expired = startAuthorize("st-expired", tenant.getSlug());
        FederatedLoginAttempt entity =
                attemptRepository.findById(expired.attemptId()).orElseThrow();
        entity.setExpiresAt(Instant.now().minusSeconds(10));
        attemptRepository.save(entity);

        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/callback",
                                        app.getSlug(),
                                        "corp-oidc")
                                .queryParam("code", "abc")
                                .queryParam("state", expired.internalState()))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));
    }

    @Test
    @DisplayName(
            "Failure paths redirect with documented error codes and audit FEDERATED_LOGIN_FAILED without leaking secrets")
    void testFailurePathsMapErrorCodesAndAudit() throws Exception {
        // 1. access_denied from provider
        AuthorizedAttempt denied = startAuthorize("st-denied", tenant.getSlug());
        assertErrorRedirect(
                denied.internalState(), "x", "access_denied", "st-denied", "access_denied");

        // 2. provider error param other than access_denied -> provider_error
        AuthorizedAttempt provErr = startAuthorize("st-proverr", tenant.getSlug());
        assertErrorRedirect(
                provErr.internalState(), "x", "server_error", "st-proverr", "provider_error");

        // 3. HTTP communication failure -> provider_error
        AuthorizedAttempt commErr = startAuthorize("st-comm", tenant.getSlug());
        when(httpClient.exchangeCode(
                        anyString(),
                        eq("code-comm-fail"),
                        anyString(),
                        anyString(),
                        anyString(),
                        anyString()))
                .thenThrow(new IdentityProviderCommunicationException("timeout"));
        assertErrorRedirect(
                commErr.internalState(), "code-comm-fail", null, "st-comm", "provider_error");

        // 4. Unverified email -> email_not_verified
        AuthorizedAttempt unverified = startAuthorize("st-unverified", tenant.getSlug());
        String unverifiedJwt =
                oidcProvider.signIdToken(
                        "sub-unv",
                        "unv@example.com",
                        false,
                        unverified.nonce(),
                        "rp-client-id",
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        when(httpClient.exchangeCode(
                        anyString(),
                        eq("code-unv"),
                        anyString(),
                        anyString(),
                        anyString(),
                        anyString()))
                .thenReturn(unverifiedJwt);
        assertErrorRedirect(
                unverified.internalState(),
                "code-unv",
                null,
                "st-unverified",
                "email_not_verified");

        // 5. Wrong nonce -> invalid_provider_response
        AuthorizedAttempt badNonce = startAuthorize("st-badnonce", tenant.getSlug());
        String badNonceJwt =
                oidcProvider.signIdToken(
                        "sub-bn",
                        "bn@example.com",
                        true,
                        "wrong-nonce",
                        "rp-client-id",
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        when(httpClient.exchangeCode(
                        anyString(),
                        eq("code-bn"),
                        anyString(),
                        anyString(),
                        anyString(),
                        anyString()))
                .thenReturn(badNonceJwt);
        assertErrorRedirect(
                badNonce.internalState(),
                "code-bn",
                null,
                "st-badnonce",
                "invalid_provider_response");

        // 6. Active password user -> account_exists_use_password
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("pwuser@example.com")
                        .passwordHash(passwordService.hash("ValidPassword123!"))
                        .status(UserStatus.ACTIVE)
                        .build());
        AuthorizedAttempt pwConflict = startAuthorize("st-pw", tenant.getSlug());
        String pwConflictJwt =
                oidcProvider.signIdToken(
                        "sub-pw",
                        "pwuser@example.com",
                        true,
                        pwConflict.nonce(),
                        "rp-client-id",
                        Instant.now().minusSeconds(5),
                        Instant.now().plusSeconds(300));
        when(httpClient.exchangeCode(
                        anyString(),
                        eq("code-pw"),
                        anyString(),
                        anyString(),
                        anyString(),
                        anyString()))
                .thenReturn(pwConflictJwt);
        assertErrorRedirect(
                pwConflict.internalState(),
                "code-pw",
                null,
                "st-pw",
                "account_exists_use_password");

        // Verify all 6 failed attempts audited without secrets
        List<AuditEvent> failedEvents =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId()).stream()
                        .filter(
                                e ->
                                        AuditEventType.FEDERATED_LOGIN_FAILED
                                                .name()
                                                .equals(e.getEventType()))
                        .toList();
        assertEquals(6, failedEvents.size());
        for (AuditEvent event : failedEvents) {
            String serializedDetails = String.valueOf(event.getDetails());
            assertFalse(serializedDetails.contains(TEST_SECRET));
            assertFalse(serializedDetails.contains("code-unv"));
        }
    }

    private void assertErrorRedirect(
            String internalState,
            String code,
            String providerError,
            String expectedClientState,
            String expectedError)
            throws Exception {
        var req =
                get("/v1/{appSlug}/auth/federated/{alias}/callback", app.getSlug(), "corp-oidc")
                        .queryParam("state", internalState);
        if (code != null) {
            req.queryParam("code", code);
        }
        if (providerError != null) {
            req.queryParam("error", providerError);
        }
        MvcResult result =
                mockMvc.perform(req)
                        .andExpect(status().isFound())
                        .andExpect(
                                header().string(
                                                HttpHeaders.CACHE_CONTROL,
                                                containsString("no-store")))
                        .andExpect(header().string("Referrer-Policy", "no-referrer"))
                        .andReturn();

        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertNotNull(location);
        Map<String, String> params =
                UriComponentsBuilder.fromUri(URI.create(location))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();
        assertEquals(expectedError, params.get("error"));
        assertEquals(expectedClientState, params.get("state"));
    }

    private AuthorizedAttempt startAuthorize(String clientState, String tenantSlug)
            throws Exception {
        var req =
                get("/v1/{appSlug}/auth/federated/{alias}/authorize", app.getSlug(), "corp-oidc")
                        .queryParam("client_id", client.getClientId())
                        .queryParam("redirect_uri", REDIRECT_URI)
                        .queryParam("code_challenge", CLIENT_CHALLENGE)
                        .queryParam("code_challenge_method", "S256")
                        .queryParam("state", clientState);
        if (tenantSlug != null) {
            req.queryParam("tenant_slug", tenantSlug);
        }
        MvcResult result = mockMvc.perform(req).andExpect(status().isFound()).andReturn();
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        Map<String, String> params =
                UriComponentsBuilder.fromUri(URI.create(location))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();
        String internalState = params.get("state");
        FederatedLoginAttempt attempt =
                attemptRepository
                        .findByStateHash(secureTokenService.sha256Hex(internalState))
                        .orElseThrow();
        return new AuthorizedAttempt(attempt.getId(), internalState, params.get("nonce"));
    }

    private record AuthorizedAttempt(UUID attemptId, String internalState, String nonce) {}
}
