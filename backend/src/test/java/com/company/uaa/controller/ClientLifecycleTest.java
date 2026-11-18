package com.company.uaa.controller.management;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.SessionSubject;
import com.company.uaa.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class ClientLifecycleTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private RefreshTokenService refreshTokenService;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private AuditEventRepository auditEventRepository;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    @Test
    @DisplayName("08.3: Built-in client cannot be disabled or deleted (409 BUILT_IN_CLIENT)")
    void testBuiltInClientCannotBeDisabledOrDeleted() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-builtin-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("BuiltIn")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "BuiltIn App",
                        "builtin-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // Find the built-in client
        List<Client> clients = clientRepository.findByAppId(app.getId());
        Client builtInClient = clients.stream().filter(Client::isBuiltIn).findFirst().orElseThrow();

        // 1. Try to disable -> 409
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/clients/{clientId}/disable",
                                        app.getId(),
                                        builtInClient.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built_in_client"));

        // 2. Try to delete -> 409
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/clients/{clientId}",
                                        app.getId(),
                                        builtInClient.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built_in_client"));
    }

    @Test
    @DisplayName("08.3: Disabling client revokes all active refresh tokens for that client")
    void testDisablingClientRevokesActiveRefreshTokens() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-dis-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Disable")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Disable App",
                        "dis-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .name("Default Tenant")
                                .slug("default-tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-dis-" + UUID.randomUUID() + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        Client customClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "cl_custom_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Custom Public Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        // Start session for user with customClient
        SessionSubject.UserSession userSubject =
                new SessionSubject.UserSession(
                        user.getId(), app.getId(), tenant.getId(), customClient.getId());
        String rawRefreshToken = refreshTokenService.startSession(userSubject);

        // Verify session can refresh
        var rotationResult =
                refreshTokenService.rotate(
                        rawRefreshToken, customClient.getClientId(), app.getId());
        assertNotNull(rotationResult);

        // Disable client via API
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/clients/{clientId}/disable",
                                        app.getId(),
                                        customClient.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Refresh token must now be revoked due to CLIENT_DISABLED
        assertThrows(
                Exception.class,
                () ->
                        refreshTokenService.rotate(
                                rotationResult.rawRefreshToken(),
                                customClient.getClientId(),
                                app.getId()));
    }

    @Test
    @DisplayName(
            "08.3: Deleting a client clears registered_by_client_id on permissions without deleting them")
    void testDeletingClientSetsPermissionClientToNull() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-del-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Delete")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Delete Client App",
                        "delcl-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "cl_to_delete_"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Service Client")
                                .clientType(ClientType.CONFIDENTIAL)
                                .clientSecretHash("a".repeat(64))
                                .status(ClientStatus.ACTIVE)
                                .build());

        Permission permission =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("order:read")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .registeredByClient(client)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        // Delete client
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/clients/{clientId}",
                                        app.getId(),
                                        client.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // Client is deleted
        assertTrue(clientRepository.findById(client.getId()).isEmpty());

        // Permission still exists in DB
        Permission remainingPermission =
                permissionRepository.findById(permission.getId()).orElseThrow();
        assertNull(remainingPermission.getRegisteredByClient());
    }

    @Test
    @DisplayName("09.2: Client lifecycle operations are properly audited")
    void clientLifecycleIsAudited() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-audit-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Audit")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Audit Client App",
                        "audit-cl-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // 1. Create client
        String createJson =
                """
                {
                    "name": "Audit Test Client",
                    "clientType": "CONFIDENTIAL"
                }
                """;
        var createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(
                                                org.springframework.http.MediaType.APPLICATION_JSON)
                                        .content(createJson))
                        .andExpect(status().isCreated())
                        .andReturn();

        String clientId =
                com.jayway.jsonpath.JsonPath.read(
                        createResult.getResponse().getContentAsString(), "$.clientId");

        // 2. Update client
        String updateJson =
                """
                {
                    "name": "Updated Audit Client"
                }
                """;
        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                                        "/api/v1/apps/{appId}/clients/{clientId}",
                                        app.getId(),
                                        clientId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content(updateJson))
                .andExpect(status().isOk());

        // 3. Disable client
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/clients/{clientId}/disable",
                                        app.getId(),
                                        clientId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // 4. Enable client
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/clients/{clientId}/enable",
                                        app.getId(),
                                        clientId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        // 5. Delete client
        mockMvc.perform(
                        delete("/api/v1/apps/{appId}/clients/{clientId}", app.getId(), clientId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        List<AuditEvent> events = auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId());

        List<String> eventTypes =
                events.stream()
                        .filter(e -> "CLIENT".equals(e.getTargetType()))
                        .map(AuditEvent::getEventType)
                        .toList();

        assertTrue(eventTypes.contains(AuditEventType.CLIENT_CREATED.name()));
        assertTrue(eventTypes.contains(AuditEventType.CLIENT_UPDATED.name()));
        assertTrue(eventTypes.contains(AuditEventType.CLIENT_DISABLED.name()));
        assertTrue(eventTypes.contains(AuditEventType.CLIENT_ENABLED.name()));
        assertTrue(eventTypes.contains(AuditEventType.CLIENT_DELETED.name()));

        events.stream()
                .filter(
                        e ->
                                List.of(
                                                AuditEventType.CLIENT_CREATED.name(),
                                                AuditEventType.CLIENT_UPDATED.name(),
                                                AuditEventType.CLIENT_DISABLED.name(),
                                                AuditEventType.CLIENT_ENABLED.name(),
                                                AuditEventType.CLIENT_DELETED.name())
                                        .contains(e.getEventType()))
                .forEach(e -> assertEquals("CLIENT", e.getTargetType()));
    }
}
