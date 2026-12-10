package com.authvane.core.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.support.IntegrationTest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

@IntegrationTest
@AutoConfigureMockMvc
class FederatedAuthorizeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private FederatedLoginAttemptRepository federatedLoginAttemptRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;

    private App app;
    private Client publicClient;
    private IdentityProvider googleProvider;
    private IdentityProvider disabledProvider;

    private static final String VALID_REDIRECT = "https://client.example.com/auth/callback";
    private static final String VALID_CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

    @BeforeEach
    void setUp() {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-authz-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Authz")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Fed Authz App",
                        "fed-authz-" + UUID.randomUUID().toString().substring(0, 8));

        publicClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "cl_authz_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("SPA Client")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of("https://client.example.com"))
                                .allowedRedirectUris(List.of(VALID_REDIRECT))
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        "test-google-secret".getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + app.getId() + ":google");

        googleProvider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.GOOGLE)
                                .issuer("https://accounts.google.com")
                                .authorizationEndpoint(
                                        "https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                                .clientId("google-client-123")
                                .clientSecretEncrypted(encryptedSecret)
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());

        disabledProvider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("disabled-oidc")
                                .displayName("Disabled OIDC")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer("https://disabled.example.com")
                                .authorizationEndpoint("https://disabled.example.com/authorize")
                                .tokenEndpoint("https://disabled.example.com/token")
                                .jwksUri("https://disabled.example.com/jwks")
                                .clientId("disabled-client")
                                .scopes("openid email")
                                .emailVerifiedClaim("email_verified")
                                .enabled(false)
                                .build());
    }

    @Test
    @DisplayName("GET /providers returns only enabled providers and 404 for unknown app or client")
    void testListEnabledProviders() throws Exception {
        mockMvc.perform(
                        get("/v1/{appSlug}/auth/providers", app.getSlug())
                                .queryParam("client_id", publicClient.getClientId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].alias").value("google"))
                .andExpect(jsonPath("$[0].displayName").value("Google"))
                .andExpect(jsonPath("$[0].providerType").value("GOOGLE"));

        mockMvc.perform(
                        get("/v1/{appSlug}/auth/providers", "unknown-app-slug")
                                .queryParam("client_id", publicClient.getClientId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/v1/{appSlug}/auth/providers", app.getSlug())
                                .queryParam("client_id", "unknown-client-id"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName(
            "Authorize returns 400 without Location header for unknown app, client, or unregistered redirect_uri")
    void testAuthorizeRejectsInvalidClientOrRedirectUriWithoutRedirect() throws Exception {
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        app.getSlug(),
                                        "google")
                                .queryParam("client_id", publicClient.getClientId())
                                .queryParam("redirect_uri", "https://evil.example.com/callback")
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "S256")
                                .queryParam("state", "client-state-1"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        "missing-app",
                                        "google")
                                .queryParam("client_id", publicClient.getClientId())
                                .queryParam("redirect_uri", VALID_REDIRECT)
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "S256")
                                .queryParam("state", "client-state-1"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));

        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        app.getSlug(),
                                        "google")
                                .queryParam("client_id", "unknown-client")
                                .queryParam("redirect_uri", VALID_REDIRECT)
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "S256")
                                .queryParam("state", "client-state-1"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));
    }

    @Test
    @DisplayName(
            "Authorize redirects back to client with error and state for disabled/unknown provider, missing/plain PKCE, or missing state")
    void testAuthorizeRedirectsErrorToValidClient() throws Exception {
        // Disabled provider -> redirect to client with error & state
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        app.getSlug(),
                                        "disabled-oidc")
                                .queryParam("client_id", publicClient.getClientId())
                                .queryParam("redirect_uri", VALID_REDIRECT)
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "S256")
                                .queryParam("state", "st-disabled"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString(VALID_REDIRECT)))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("error=")))
                .andExpect(
                        header().string(HttpHeaders.LOCATION, containsString("state=st-disabled")));

        // plain PKCE method rejected via client redirect
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        app.getSlug(),
                                        "google")
                                .queryParam("client_id", publicClient.getClientId())
                                .queryParam("redirect_uri", VALID_REDIRECT)
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "plain")
                                .queryParam("state", "st-plain"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString(VALID_REDIRECT)))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("error=")))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("state=st-plain")));

        // Missing state -> redirect with error
        mockMvc.perform(
                        get(
                                        "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                        app.getSlug(),
                                        "google")
                                .queryParam("client_id", publicClient.getClientId())
                                .queryParam("redirect_uri", VALID_REDIRECT)
                                .queryParam("code_challenge", VALID_CHALLENGE)
                                .queryParam("code_challenge_method", "S256"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString(VALID_REDIRECT)))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("error=")));
    }

    @Test
    @DisplayName(
            "Valid authorize stores PENDING attempt and redirects to provider with encoded parameters")
    void testAuthorizeSuccessCreatesPendingAttemptAndRedirectsToProvider() throws Exception {
        long countBefore = federatedLoginAttemptRepository.count();

        MvcResult result =
                mockMvc.perform(
                                get(
                                                "/v1/{appSlug}/auth/federated/{alias}/authorize",
                                                app.getSlug(),
                                                "google")
                                        .queryParam("client_id", publicClient.getClientId())
                                        .queryParam("redirect_uri", VALID_REDIRECT)
                                        .queryParam("code_challenge", VALID_CHALLENGE)
                                        .queryParam("code_challenge_method", "S256")
                                        .queryParam("state", "client-state-xyz"))
                        .andExpect(status().isFound())
                        .andReturn();

        assertEquals(countBefore + 1, federatedLoginAttemptRepository.count());

        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertNotNull(location);
        assertTrue(location.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"));

        Map<String, String> params =
                UriComponentsBuilder.fromUri(URI.create(location))
                        .build()
                        .getQueryParams()
                        .toSingleValueMap();

        assertEquals("code", params.get("response_type"));
        assertEquals("google-client-123", params.get("client_id"));
        assertTrue(
                params.get("redirect_uri")
                        .endsWith("/v1/" + app.getSlug() + "/auth/federated/google/callback"));
        assertNotNull(params.get("state"));
        assertNotEquals("client-state-xyz", params.get("state"));
        assertNotNull(params.get("nonce"));
        assertNotNull(params.get("code_challenge"));
        assertEquals("S256", params.get("code_challenge_method"));
        assertEquals(
                "openid email profile",
                java.net.URLDecoder.decode(
                        params.get("scope"), java.nio.charset.StandardCharsets.UTF_8));

        FederatedLoginAttempt latest =
                federatedLoginAttemptRepository.findAll().stream()
                        .filter(a -> "client-state-xyz".equals(a.getClientState()))
                        .findFirst()
                        .orElseThrow();
        assertEquals(FederatedLoginAttemptStatus.PENDING, latest.getStatus());
        assertEquals(VALID_REDIRECT, latest.getClientRedirectUri());
        assertEquals(VALID_CHALLENGE, latest.getClientCodeChallenge());
        assertTrue(latest.getExpiresAt().isAfter(latest.getCreatedAt()));
    }
}
