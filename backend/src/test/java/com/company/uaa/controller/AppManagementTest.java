package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.client.ConsoleClients;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.SessionSubject;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private RefreshTokenService refreshTokenService;

    @Autowired private AuditEventRepository auditEventRepository;

    private AppManager manager1;
    private AppManager manager2;
    private App app1;
    private App app2;
    private IssuedAccessToken tokenManager1;

    @BeforeEach
    void setUp() {
        manager1 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr1-" + UUID.randomUUID() + "@example.com")
                                .firstName("Manager")
                                .lastName("One")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        manager2 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr2-" + UUID.randomUUID() + "@example.com")
                                .firstName("Manager")
                                .lastName("Two")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        manager1.getId(),
                        "Manager 1 App",
                        "mgr1-app-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        manager2.getId(),
                        "Manager 2 App",
                        "mgr2-app-" + UUID.randomUUID().toString().substring(0, 8));

        tokenManager1 = accessTokenIssuer.issueForAppManager(manager1);
    }

    @Test
    @DisplayName("GET /api/v1/apps lists only apps where manager has active membership")
    void testListApps() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokenManager1.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(app1.getId().toString()))
                .andExpect(jsonPath("$[0].slug").value(app1.getSlug()))
                .andExpect(jsonPath("$[0].primaryOwner").value(true));
    }

    @Test
    @DisplayName("Accessing non-member app returns 403 Forbidden")
    void testNonMemberAppForbidden() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/" + app2.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokenManager1.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Non-primary owner member cannot disable app (returns 403 Forbidden)")
    void testNonPrimaryOwnerCannotDisable() throws Exception {
        // Add manager1 as non-primary member to app2
        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app2)
                        .appManager(manager1)
                        .primaryOwner(false)
                        .status(AppMembershipStatus.ACTIVE)
                        .build());

        mockMvc.perform(
                        post("/api/v1/apps/" + app2.getId() + "/disable")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokenManager1.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Primary owner can disable app; revokes app refresh tokens")
    void testPrimaryOwnerDisablesApp() throws Exception {
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("tenant-" + UUID.randomUUID())
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app1)
                                .clientId("client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("Jane")
                                .lastName("Doe")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());

        String rawToken =
                refreshTokenService.startSession(
                        new SessionSubject.UserSession(
                                user.getId(), app1.getId(), tenant.getId(), client.getId()));

        // Disable app
        mockMvc.perform(
                        post("/api/v1/apps/" + app1.getId() + "/disable")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokenManager1.tokenValue()))
                .andExpect(status().isNoContent());

        App disabledApp = appRepository.findById(app1.getId()).orElseThrow();
        assertEquals(AppStatus.DISABLED, disabledApp.getStatus());

        // Refresh token must be revoked
        RefreshToken rt =
                refreshTokenRepository.findAll().stream()
                        .filter(t -> t.getApp() != null && t.getApp().getId().equals(app1.getId()))
                        .findFirst()
                        .orElseThrow();
        assertEquals(RevocationReason.APP_DISABLED, rt.getRevokedReason());
    }

    @Test
    @DisplayName("Regular app user token calling /api/v1/apps gets 403 Forbidden")
    void testAppUserCallingAppsEndpointForbidden() throws Exception {
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .slug("tenant-" + UUID.randomUUID())
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository
                        .findByAppIdAndClientId(app1.getId(), ConsoleClients.forApp(app1.getSlug()))
                        .orElseThrow();

        User user =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("User")
                                .lastName("Two")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());

        IssuedAccessToken userToken =
                accessTokenIssuer.issueForUser(user, app1, tenant, client, List.of("ROLE_USER"));

        mockMvc.perform(
                        get("/api/v1/apps")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + userToken.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("09.2: Disabling and enabling app are properly audited")
    void disableAndEnableAreAudited() throws Exception {
        String token = "Bearer " + tokenManager1.tokenValue();

        // Disable app
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/disable", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Enable app
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/enable", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        List<AuditEvent> events =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(app1.getId());

        List<String> eventTypes =
                events.stream()
                        .filter(e -> "APP".equals(e.getTargetType()))
                        .map(AuditEvent::getEventType)
                        .toList();

        org.junit.jupiter.api.Assertions.assertTrue(
                eventTypes.contains(AuditEventType.APP_DISABLED.name()));
        org.junit.jupiter.api.Assertions.assertTrue(
                eventTypes.contains(AuditEventType.APP_ENABLED.name()));

        events.stream()
                .filter(
                        e ->
                                List.of(
                                                AuditEventType.APP_DISABLED.name(),
                                                AuditEventType.APP_ENABLED.name())
                                        .contains(e.getEventType()))
                .forEach(e -> assertEquals("APP", e.getTargetType()));
    }
}
