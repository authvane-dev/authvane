package com.company.uaa.controller.management;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.tenant.UpdateTenantRequest;
import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class TenantManagerSelfAccessTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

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
    private User tenantManagerUser;
    private String tenantManagerToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + suffix + "@selfaccess.com")
                                .passwordHash("$argon2id$v=19$m=65536,t=3,p=1$fakehash")
                                .firstName("App")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(), "Self Access App " + suffix, "self-app-" + suffix);

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        tenant1 =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        tenant2 =
                tenantProvisioningService.createTenant(
                        app.getId(), "tenant-two-" + suffix, "Second Tenant", false);

        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();

        tenantManagerUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email("tm-" + suffix + "@selfaccess.com")
                                .firstName("Self")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .build());

        userRoleRepository.save(new UserRole(tenantManagerUser, tmRole, tenant1));

        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant1,
                        consoleClient,
                        List.of(BuiltInRoles.TENANT_MANAGER));
        tenantManagerToken = "Bearer " + token.tokenValue();
    }

    @Test
    @DisplayName("14.3.1: Tenant Manager reads own tenant, cannot read another tenant")
    void testReadTenantSelfAndOther() throws Exception {
        // Can read own tenant
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenant1.getId().toString()))
                .andExpect(jsonPath("$.name").value(tenant1.getName()));

        // Cannot read other tenant
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant2.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("14.3.2: Tenant Manager cannot update, disable, enable, or delete tenant (403)")
    void testTenantManagerCannotModifyTenant() throws Exception {
        // Update (PATCH)
        UpdateTenantRequest updateRequest =
                UpdateTenantRequest.builder().name("Modified Name").build();
        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isForbidden());

        // Disable
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/disable",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());

        // Enable
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/enable",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());

        // Delete
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "14.3.3: GET /api/v1/me returns tenant information and isTenantManager: true for Tenant Manager")
    void testMeEndpointForTenantManager() throws Exception {
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("USER"))
                .andExpect(jsonPath("$.email").value(tenantManagerUser.getEmail()))
                .andExpect(jsonPath("$.firstName").value(tenantManagerUser.getFirstName()))
                .andExpect(jsonPath("$.lastName").value(tenantManagerUser.getLastName()))
                .andExpect(jsonPath("$.appId").value(app.getId().toString()))
                .andExpect(jsonPath("$.appSlug").value(app.getSlug()))
                .andExpect(jsonPath("$.tenantId").value(tenant1.getId().toString()))
                .andExpect(jsonPath("$.tenantName").value(tenant1.getName()))
                .andExpect(jsonPath("$.isTenantManager").value(true));
    }
}
