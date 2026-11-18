package com.company.uaa.controller.access;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AccessRuleInterceptorTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;

    private App testApp;
    private Tenant testTenant;
    private AppManager ownerManager;
    private AppManager strangerManager;
    private User tenantManagerUser;

    private String ownerToken;
    private String strangerToken;
    private String tenantManagerToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Create owner manager and app
        ownerManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + suffix + "@test.com")
                                .passwordHash("hashed")
                                .firstName("Owner")
                                .lastName("Test")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        testApp =
                appProvisioningService.createApp(
                        ownerManager.getId(), "Test App " + suffix, "test-app-" + suffix);

        // 2. Create stranger manager (not a member of testApp)
        strangerManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("stranger-" + suffix + "@test.com")
                                .passwordHash("hashed")
                                .firstName("Stranger")
                                .lastName("Test")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // 3. Create tenant and tenant manager user
        testTenant =
                tenantProvisioningService.createTenant(
                        testApp.getId(), "tenant-" + suffix, "Test Tenant " + suffix, false);

        tenantManagerUser =
                userRepository.save(
                        User.builder()
                                .app(testApp)
                                .tenant(testTenant)
                                .email("tm-" + suffix + "@test.com")
                                .passwordHash("hashed")
                                .firstName("Tenant")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .build());

        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(testTenant.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        userRoleRepository.save(new UserRole(tenantManagerUser, tmRole, testTenant));

        // 4. Issue tokens
        IssuedAccessToken ownerIssued = accessTokenIssuerService.issueForAppManager(ownerManager);
        ownerToken = ownerIssued.tokenValue();

        IssuedAccessToken strangerIssued =
                accessTokenIssuerService.issueForAppManager(strangerManager);
        strangerToken = strangerIssued.tokenValue();

        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(testApp.getId(), "console_" + testApp.getSlug())
                        .orElseThrow();
        IssuedAccessToken tmIssued =
                accessTokenIssuerService.issueForUser(
                        tenantManagerUser,
                        testApp,
                        testTenant,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));
        tenantManagerToken = tmIssued.tokenValue();
    }

    @Test
    @DisplayName("Invalid UUID path variable returns bad request (400), not 500")
    void invalidUuidPathVariableReturnsBadRequest() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/not-a-uuid")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "Unauthorized POST with invalid body returns forbidden (403), authorization checked"
                    + " before validation")
    void unauthorizedPostWithInvalidBodyReturnsForbidden() throws Exception {
        // strangerManager is not a member of testApp.
        // Send an invalid (empty JSON) body to POST /api/v1/apps/{appId}/clients
        // Because access rule check runs in HandlerInterceptor (preHandle), it must return 403,
        // not 400 validation error.
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", testApp.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + strangerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Tenant Manager can list active permissions (200)")
    void tenantManagerCanListActivePermissions() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/permissions", testApp.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantManagerToken))
                .andExpect(status().isOk());
    }
}
