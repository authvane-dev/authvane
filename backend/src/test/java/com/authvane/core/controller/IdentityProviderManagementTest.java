package com.authvane.core.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserIdentity;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.UserIdentityRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.KeyEncryptionService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class IdentityProviderManagementTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private PasswordService passwordService;
    @Autowired private AccessTokenIssuerService accessTokenIssuer;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserIdentityRepository userIdentityRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;

    private App app;
    private App otherApp;
    private Tenant tenant;
    private String managerToken;
    private String otherManagerToken;

    @BeforeEach
    void setUp() {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        app =
                appProvisioningService.createApp(
                        manager.getId(),
                        "Provider App",
                        "idp-app-" + UUID.randomUUID().toString().substring(0, 8));
        tenant = tenantProvisioningService.createTenant(app.getId(), "default", "Default", false);
        managerToken = "Bearer " + accessTokenIssuer.issueForAppManager(manager).tokenValue();

        AppManager otherManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("other-" + UUID.randomUUID() + "@example.com")
                                .firstName("Other")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        otherApp =
                appProvisioningService.createApp(
                        otherManager.getId(),
                        "Other App",
                        "other-app-" + UUID.randomUUID().toString().substring(0, 8));
        otherManagerToken =
                "Bearer " + accessTokenIssuer.issueForAppManager(otherManager).tokenValue();
    }

    private Map<String, Object> validGooglePayload(String alias, String secret, boolean enabled) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("alias", alias);
        body.put("displayName", "Google");
        body.put("providerType", "GOOGLE");
        body.put("issuer", "https://accounts.google.com");
        body.put("authorizationEndpoint", "https://accounts.google.com/o/oauth2/v2/auth");
        body.put("tokenEndpoint", "https://oauth2.googleapis.com/token");
        body.put("jwksUri", "https://www.googleapis.com/oauth2/v3/certs");
        body.put("clientId", "google-client-123");
        if (secret != null) {
            body.put("clientSecret", secret);
        }
        body.put("scopes", "openid email profile");
        body.put("emailVerifiedClaim", "email_verified");
        body.put("enabled", enabled);
        return body;
    }

    @Test
    @DisplayName("CRUD lifecycle encrypts secret, hides secret in responses, preserves secret on partial PATCH, and writes audit events")
    void crudLifecycle() throws Exception {
        String rawSecret = "super-secret-value-1";
        MvcResult createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        validGooglePayload(
                                                                "google", rawSecret, true))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.alias").value("google"))
                        .andExpect(jsonPath("$.displayName").value("Google"))
                        .andExpect(jsonPath("$.providerType").value("GOOGLE"))
                        .andExpect(jsonPath("$.clientSecretSet").value(true))
                        .andExpect(jsonPath("$.linkedUserCount").value(0))
                        .andExpect(
                                jsonPath("$.callbackUrl")
                                        .value(
                                                "http://localhost:8080/v1/"
                                                        + app.getSlug()
                                                        + "/auth/federated/google/callback"))
                        .andExpect(jsonPath("$.enabled").value(true))
                        .andExpect(content().string(not(containsString(rawSecret))))
                        .andReturn();

        JsonNode created =
                objectMapper.readTree(createResult.getResponse().getContentAsString());
        UUID providerId = UUID.fromString(created.get("id").asText());

        // Stored secret is encrypted with identity-provider:{appId}:{alias}
        IdentityProvider stored = identityProviderRepository.findById(providerId).orElseThrow();
        assertNotEquals(rawSecret, stored.getClientSecretEncrypted());
        byte[] decrypted =
                keyEncryptionService.decrypt(
                        stored.getClientSecretEncrypted(),
                        "identity-provider:" + app.getId() + ":google");
        assertEquals(rawSecret, new String(decrypted));

        // List & Get
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(providerId.toString()))
                .andExpect(content().string(not(containsString(rawSecret))));

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        app.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientSecretSet").value(true))
                .andExpect(content().string(not(containsString(rawSecret))));

        // PATCH without clientSecret keeps existing secret and ignores immutable alias/providerType
        Map<String, Object> patchPayload = new LinkedHashMap<>();
        patchPayload.put("displayName", "Google Workspace");
        patchPayload.put("enabled", false);
        patchPayload.put("alias", "hacked-alias");
        patchPayload.put("providerType", "OIDC");

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        app.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(patchPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Google Workspace"))
                .andExpect(jsonPath("$.alias").value("google"))
                .andExpect(jsonPath("$.providerType").value("GOOGLE"))
                .andExpect(jsonPath("$.clientSecretSet").value(true))
                .andExpect(jsonPath("$.enabled").value(false));

        IdentityProvider afterPatch = identityProviderRepository.findById(providerId).orElseThrow();
        assertEquals(
                rawSecret,
                new String(
                        keyEncryptionService.decrypt(
                                afterPatch.getClientSecretEncrypted(),
                                "identity-provider:" + app.getId() + ":google")));

        // Delete succeeds when no users linked
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        app.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isNoContent());

        assertTrue(identityProviderRepository.findById(providerId).isEmpty());

        List<String> eventTypes =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId()).stream()
                        .map(AuditEvent::getEventType)
                        .toList();
        assertTrue(eventTypes.contains(AuditEventType.IDENTITY_PROVIDER_CREATED.name()));
        assertTrue(eventTypes.contains(AuditEventType.IDENTITY_PROVIDER_UPDATED.name()));
        assertTrue(eventTypes.contains(AuditEventType.IDENTITY_PROVIDER_DELETED.name()));
    }

    @Test
    @DisplayName("Validation rejects bad alias, remote http URL, scopes without openid, and enabling without secret")
    void validationErrors() throws Exception {
        // Bad alias
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                validGooglePayload(
                                                        "Bad Alias!", "secret", false))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // Remote http URL
        Map<String, Object> httpUrl = validGooglePayload("oidc-http", "secret", false);
        httpUrl.put("issuer", "http://idp.remote.example.com");
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(httpUrl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // Scopes without openid
        Map<String, Object> noOpenid = validGooglePayload("oidc-scopes", "secret", false);
        noOpenid.put("scopes", "email profile");
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(noOpenid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // Enabling without secret
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                validGooglePayload("no-secret", null, true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("Duplicate alias returns 409, cross-app provider returns 404, and linked users block delete with 409 identity_provider_in_use")
    void conflictAndCrossAppIsolationAndDeleteGuard() throws Exception {
        MvcResult createdRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        validGooglePayload(
                                                                "google", "secret-1", true))))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID providerId =
                UUID.fromString(
                        objectMapper
                                .readTree(createdRes.getResponse().getContentAsString())
                                .get("id")
                                .asText());

        // Duplicate alias
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                validGooglePayload("google", "secret-2", true))))
                .andExpect(status().isConflict());

        // Another app manager cannot access this app
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/identity-providers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, otherManagerToken))
                .andExpect(status().isForbidden());

        // Another app's provider returns 404 when queried under otherApp
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        otherApp.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, otherManagerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));

        // Linked user blocks delete with 409 identity_provider_in_use
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("linked-" + UUID.randomUUID() + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        IdentityProvider provider = identityProviderRepository.findById(providerId).orElseThrow();
        userIdentityRepository.save(
                UserIdentity.builder()
                        .user(user)
                        .app(app)
                        .identityProvider(provider)
                        .providerSubject("google-sub-1")
                        .build());

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        app.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedUserCount").value(1));

        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/identity-providers/{providerId}",
                                        app.getId(),
                                        providerId)
                                .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("identity_provider_in_use"));
    }
}
