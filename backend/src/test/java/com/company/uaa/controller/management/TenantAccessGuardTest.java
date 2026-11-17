package com.company.uaa.controller.management;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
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
class TenantAccessGuardTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired
    private com.company.uaa.service.tenant.TenantProvisioningService tenantProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app;
    private Tenant tenant1;
    private Tenant tenant2;
    private Client consoleClient;
    private Client productClient;
    private User tenantManagerUser;
    private User regularUser;
    private Role tmRoleTenant1;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + suffix + "@guard.com")
                                .passwordHash("$argon2id$v=19$m=65536,t=3,p=1$fakehash")
                                .firstName("App")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(), "Guard App " + suffix, "guard-app-" + suffix);

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();

        // Create standard product client
        productClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("product_client_" + suffix)
                                .name("Product App")
                                .clientType(ClientType.PUBLIC)
                                .allowedOrigins(List.of("http://localhost:3000"))
                                .builtIn(false)
                                .status(ClientStatus.ACTIVE)
                                .build());

        // Default tenant
        tenant1 =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        // Second tenant
        tenant2 =
                tenantProvisioningService.createTenant(
                        app.getId(), "tenant-two-" + suffix, "Second Tenant", false);

        tmRoleTenant1 =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();

        // Active tenant manager user in tenant1
        tenantManagerUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email("tm-" + suffix + "@test.com")
                                .passwordHash("pwd")
                                .firstName("Tenant")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .build());

        userRoleRepository.save(new UserRole(tenantManagerUser, tmRoleTenant1, tenant1));

        // Regular user in tenant1 without TENANT_MANAGER role
        regularUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email("reg-" + suffix + "@test.com")
                                .passwordHash("pwd")
                                .firstName("Regular")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("14.1.1: Tenant Manager accesses their own tenant")
    void testTenantManagerAccessesOwnTenant() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenant1.getId().toString()))
                .andExpect(jsonPath("$.slug").value(tenant1.getSlug()));
    }

    @Test
    @DisplayName("14.1.2: Tenant Manager cannot access another tenant")
    void testTenantManagerCannotAccessAnotherTenant() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant2.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("14.1.3: Revoked Tenant Manager's next request receives 403 immediately")
    void testRevokedTenantManagerReceives403() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));

        // Before revocation: 200 OK
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk());

        // Revoke role in database
        UserRole userRole =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                tenantManagerUser.getId(),
                                tenant1.getId(),
                                BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        userRoleRepository.delete(userRole);

        // Next request receives 403 Forbidden even with still-valid JWT
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("14.1.4: User without Tenant Manager role cannot access tenant")
    void testUserWithoutTenantManagerRoleCannotAccess() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(regularUser, app, tenant1, consoleClient, List.of());

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("14.1.5: User token from product client cannot access console tenant endpoint")
    void testTokenFromProductClientCannotAccess() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        productClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("14.1.6: Tenant Manager cannot access app-level resources or tenant list")
    void testTenantManagerCannotAccessAppLevelResources() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));
        String authHeader = "Bearer " + token.tokenValue();

        // 1. App level resource
        mockMvc.perform(
                        get("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());

        // 2. Clients list
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());

        // 3. Managers list
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/managers", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());

        // 4. Role templates
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/role-templates", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());

        // 5. Signing keys
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/signing-keys", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());

        // 6. Tenant list
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isForbidden());
    }
}
