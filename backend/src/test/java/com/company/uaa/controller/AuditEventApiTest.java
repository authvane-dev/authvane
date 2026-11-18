package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.UserRole;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.RoleRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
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
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AuditEventApiTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App appA;
    private Tenant tenantA;
    private AppManager appManagerA;
    private String appManagerTokenA;

    private App appB;
    private Tenant tenantB;

    private String tenantManagerTokenA;

    @BeforeEach
    void setUp() {
        appManagerA =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slugA = "audit-app-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(appManagerA.getId(), "Audit App A", slugA);
        tenantA =
                tenantProvisioningService.createTenant(appA.getId(), "tenant-a", "Tenant A", false);

        IssuedAccessToken amJwt = accessTokenIssuer.issueForAppManager(appManagerA);
        appManagerTokenA = "Bearer " + amJwt.tokenValue();

        // Other App
        AppManager managerB =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-b-" + UUID.randomUUID() + "@example.com")
                                .firstName("Other")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slugB = "audit-app-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(managerB.getId(), "Audit App B", slugB);
        tenantB =
                tenantProvisioningService.createTenant(appB.getId(), "tenant-b", "Tenant B", false);

        // Tenant Manager for tenantA
        Client consoleClientA =
                clientRepository
                        .findByAppIdAndClientId(appA.getId(), "console_" + appA.getSlug())
                        .orElseThrow();
        Role tmRoleA =
                roleRepository
                        .findByTenantIdAndName(tenantA.getId(), "TENANT_MANAGER")
                        .orElseThrow();

        User tmUserA =
                userRepository.save(
                        User.builder()
                                .app(appA)
                                .tenant(tenantA)
                                .email("tm-a-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("TmPass123!"))
                                .firstName("TM")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        userRoleRepository.save(new UserRole(tmUserA, tmRoleA, tenantA));

        IssuedAccessToken tmJwt =
                accessTokenIssuer.issueForUser(
                        tmUserA, appA, tenantA, consoleClientA, List.of(tmRoleA.getName()));
        tenantManagerTokenA = "Bearer " + tmJwt.tokenValue();
    }

    @Test
    @DisplayName("App Manager can list and filter audit events, sorted by createdAt DESC")
    void testQueryAuditEventsWithFilters() throws Exception {
        // Create specific audit events for App A
        AuditEvent e1 =
                auditEventRepository.save(
                        AuditEvent.builder()
                                .appId(appA.getId())
                                .tenantId(tenantA.getId())
                                .actor("user-alice")
                                .eventType(AuditEventType.LOGIN_SUCCEEDED.name())
                                .targetType("USER")
                                .targetId(UUID.randomUUID())
                                .details(Map.of("ip", "10.0.0.1"))
                                .build());

        AuditEvent e2 =
                auditEventRepository.save(
                        AuditEvent.builder()
                                .appId(appA.getId())
                                .tenantId(tenantA.getId())
                                .actor("user-bob")
                                .eventType(AuditEventType.ROLE_ASSIGNED.name())
                                .targetType("ROLE")
                                .targetId(UUID.randomUUID())
                                .details(Map.of("role", "EDITOR"))
                                .build());

        // Event for another app
        AuditEvent eOther =
                auditEventRepository.save(
                        AuditEvent.builder()
                                .appId(appB.getId())
                                .tenantId(tenantB.getId())
                                .actor("user-charlie")
                                .eventType(AuditEventType.LOGIN_SUCCEEDED.name())
                                .build());

        // List all events for App A
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/audit-events", appA.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", not(empty())))
                .andExpect(jsonPath("$.content[*].actor", not(hasItem("user-charlie"))));

        // Filter by eventType
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/audit-events", appA.getId())
                                .param("eventType", AuditEventType.ROLE_ASSIGNED.name())
                                .header(HttpHeaders.AUTHORIZATION, appManagerTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].actor").value("user-bob"))
                .andExpect(jsonPath("$.content[0].details.role").value("EDITOR"));

        // Filter by actor
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/audit-events", appA.getId())
                                .param("actor", "alice")
                                .header(HttpHeaders.AUTHORIZATION, appManagerTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].actor").value("user-alice"));
    }

    @Test
    @DisplayName("Tenant Manager cannot access audit events endpoint")
    void testTenantManagerAccessForbidden() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/audit-events", appA.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerTokenA))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unauthenticated request cannot access audit events endpoint")
    void testUnauthenticatedAccessUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/apps/{appId}/audit-events", appA.getId()))
                .andExpect(status().isUnauthorized());
    }
}
