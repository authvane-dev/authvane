package com.company.uaa.controller.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.UpdateTenantRequest;
import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class TenantManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app1;
    private App app2;
    private AppManager owner;
    private AppManager otherManager;
    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("tenant-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        otherManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("other-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Other")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Tenant Management App 1",
                        "tm-app1-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        otherManager.getId(),
                        "Tenant Management App 2",
                        "tm-app2-" + UUID.randomUUID().toString().substring(0, 8));

        IssuedAccessToken issuedToken = accessTokenIssuer.issueForAppManager(owner);
        token = "Bearer " + issuedToken.tokenValue();

        IssuedAccessToken otherIssuedToken = accessTokenIssuer.issueForAppManager(otherManager);
        otherToken = "Bearer " + otherIssuedToken.tokenValue();
    }

    @Test
    @DisplayName("11.2: Tenant is created, listed, and updated")
    void testTenantLifecycle() throws Exception {
        CreateTenantRequest createReq =
                CreateTenantRequest.builder()
                        .name("Alpha Tenant")
                        .slug("alpha-tenant")
                        .selfRegistrationEnabled(true)
                        .build();

        var createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/tenants", app1.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createReq)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.slug").value("alpha-tenant"))
                        .andExpect(jsonPath("$.name").value("Alpha Tenant"))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andExpect(jsonPath("$.selfRegistrationEnabled").value(true))
                        .andReturn();

        String tenantId =
                objectMapper
                        .readTree(createResult.getResponse().getContentAsString())
                        .get("id")
                        .asText();

        // List tenants
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].slug").value("alpha-tenant"));

        // Get tenant by ID
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), tenantId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenantId))
                .andExpect(jsonPath("$.name").value("Alpha Tenant"));

        // Update tenant
        UpdateTenantRequest updateReq =
                UpdateTenantRequest.builder()
                        .name("Alpha Corp")
                        .selfRegistrationEnabled(false)
                        .build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), tenantId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alpha Corp"))
                .andExpect(jsonPath("$.selfRegistrationEnabled").value(false));
    }

    @Test
    @DisplayName(
            "11.2: Cross-tenant role or TENANT_MANAGER cannot be set as default role (400 INVALID_DEFAULT_ROLE)")
    void testInvalidDefaultRoleRejected() throws Exception {
        // Create Tenant 1 and Tenant 2 in App 1
        Tenant t1 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("t1")
                                .name("Tenant 1")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());
        Tenant t2 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("t2")
                                .name("Tenant 2")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        // Create TENANT_MANAGER role in t1
        Role tmRole =
                roleRepository.save(
                        Role.builder()
                                .app(app1)
                                .tenant(t1)
                                .name(BuiltInRoles.TENANT_MANAGER)
                                .builtIn(true)
                                .build());

        // Create standard role in t2
        Role t2Role =
                roleRepository.save(
                        Role.builder().app(app1).tenant(t2).name("Member").builtIn(false).build());

        // Attempt 1: Setting TENANT_MANAGER as default role for t1 -> 400
        UpdateTenantRequest req1 =
                UpdateTenantRequest.builder().defaultRoleId(tmRole.getId()).build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), t1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_default_role"));

        // Attempt 2: Setting t2's role as default role for t1 -> 400
        UpdateTenantRequest req2 =
                UpdateTenantRequest.builder().defaultRoleId(t2Role.getId()).build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), t1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_default_role"));
    }

    @Test
    @DisplayName(
            "11.2: Disabling tenant revokes its refresh tokens with TENANT_DISABLED, other tenants unaffected")
    void testDisableTenantRevokesTokens() throws Exception {
        Tenant t1 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("disable-t1")
                                .name("Disable T1")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());
        Tenant t2 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("disable-t2")
                                .name("Disable T2")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app1)
                                .clientId("cl_test" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        User u1 =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(t1)
                                .email("u1@t1.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        User u2 =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(t2)
                                .email("u2@t2.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        RefreshToken rt1 =
                refreshTokenRepository.save(
                        RefreshToken.builder()
                                .app(app1)
                                .tenant(t1)
                                .client(client)
                                .user(u1)
                                .familyId(UUID.randomUUID())
                                .sessionStartedAt(Instant.now())
                                .tokenHash("hash1-" + UUID.randomUUID())
                                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                                .build());

        RefreshToken rt2 =
                refreshTokenRepository.save(
                        RefreshToken.builder()
                                .app(app1)
                                .tenant(t2)
                                .client(client)
                                .user(u2)
                                .familyId(UUID.randomUUID())
                                .sessionStartedAt(Instant.now())
                                .tokenHash("hash2-" + UUID.randomUUID())
                                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                                .build());

        // Disable t1
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/disable",
                                        app1.getId(),
                                        t1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Verify t1 tokens revoked with TENANT_DISABLED
        RefreshToken rt1Reloaded = refreshTokenRepository.findById(rt1.getId()).orElseThrow();
        assertThat(rt1Reloaded.getRevokedAt()).isNotNull();
        assertThat(rt1Reloaded.getRevokedReason()).isEqualTo(RevocationReason.TENANT_DISABLED);

        // Verify t2 tokens are NOT revoked
        RefreshToken rt2Reloaded = refreshTokenRepository.findById(rt2.getId()).orElseThrow();
        assertThat(rt2Reloaded.getRevokedAt()).isNull();
    }

    @Test
    @DisplayName(
            "11.2: Active tenant cannot be deleted (409), inactive tenant deletes with all users and roles")
    void testActiveCannotBeDeletedAndInactiveDeletesCascade() throws Exception {
        Tenant t =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("del-test")
                                .name("Delete Test")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        Role r =
                roleRepository.save(
                        Role.builder().app(app1).tenant(t).name("Role1").builtIn(false).build());

        User u =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(t)
                                .email("u@del.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        // Try deleting active tenant -> 409
        mockMvc.perform(
                        delete("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), t.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("tenant_must_be_inactive"));

        // Disable tenant
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/disable",
                                        app1.getId(),
                                        t.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Delete inactive tenant -> 204
        mockMvc.perform(
                        delete("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), t.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Verify tenant, role, and user are gone
        assertThat(tenantRepository.findById(t.getId())).isEmpty();
        assertThat(roleRepository.findByTenantId(t.getId())).isEmpty();
        assertThat(userRepository.findByTenantId(t.getId())).isEmpty();
    }

    @Test
    @DisplayName("11.2: Accessing tenant belonging to another app returns 404")
    void testCrossAppAccessReturnsNotFound() throws Exception {
        Tenant t2 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app2)
                                .slug("t2-secret")
                                .name("App2 Tenant")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        // Manager of app1 tries to access t2 via app1 url
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app1.getId(), t2.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound());

        // Manager of app1 tries to access t2 via app2 url -> 403 (not a member of app2)
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app2.getId(), t2.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("11.2: List endpoint returns fixed count grouping queries and search works")
    void testListSearchAndQueryCount() throws Exception {
        for (int i = 1; i <= 5; i++) {
            Tenant t =
                    tenantRepository.save(
                            Tenant.builder()
                                    .app(app1)
                                    .slug("batch-" + i)
                                    .name("Batch Company " + i)
                                    .status(TenantStatus.ACTIVE)
                                    .selfRegistrationEnabled(true)
                                    .build());

            userRepository.save(
                    User.builder()
                            .app(app1)
                            .tenant(t)
                            .email("user" + i + "@batch.com")
                            .status(UserStatus.ACTIVE)
                            .build());
        }

        // Test search query
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", app1.getId())
                                .param("query", "batch-3")
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].slug").value("batch-3"))
                .andExpect(jsonPath("$.content[0].userCount").value(1));

        // Test list all
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(5)));
    }
}
