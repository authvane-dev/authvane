package com.company.brehon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.dto.CreateRoleRequest;
import com.company.brehon.dto.UpdateRoleRequest;
import com.company.brehon.model.*;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.UserStatus;
import com.company.brehon.repository.*;
import com.company.brehon.service.AccessTokenIssuerService;
import com.company.brehon.service.AppProvisioningService;
import com.company.brehon.service.IssuedAccessToken;
import com.company.brehon.service.PasswordService;
import com.company.brehon.service.TenantProvisioningService;
import com.company.brehon.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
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
class RoleManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private PasswordService passwordService;

    private App app;
    private Tenant tenant;
    private AppManager appManager;
    private User tenantManagerUser;
    private Role tenantManagerRole;
    private Client consoleClient;

    private String tenantManagerToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        appManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + suffix + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .firstName("App")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        String appSlug = "rolemgt-app-" + suffix;
        app =
                appProvisioningService.createApp(
                        appManager.getId(), "Role Mgt App " + suffix, appSlug);

        tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();

        tenantManagerRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), "TENANT_MANAGER")
                        .orElseThrow();

        tenantManagerUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("tm-" + suffix + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .firstName("Tenant")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        userRoleRepository.save(new UserRole(tenantManagerUser, tenantManagerRole, tenant));

        IssuedAccessToken tmJwt =
                accessTokenIssuer.issueForUser(
                        tenantManagerUser,
                        app,
                        tenant,
                        consoleClient,
                        List.of(tenantManagerRole.getName()));
        tenantManagerToken = "Bearer " + tmJwt.tokenValue();
    }

    @Test
    @DisplayName("Create, update, and delete role successfully")
    void testCreateUpdateDeleteRole() throws Exception {
        CreateRoleRequest createReq =
                CreateRoleRequest.builder()
                        .name("SUPPORT_AGENT")
                        .description("Support Agent Role")
                        .build();

        String response =
                mockMvc.perform(
                                post(
                                                "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                                app.getId(),
                                                tenant.getId())
                                        .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createReq)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.name").value("SUPPORT_AGENT"))
                        .andExpect(jsonPath("$.description").value("Support Agent Role"))
                        .andExpect(jsonPath("$.builtIn").value(false))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        UUID createdRoleId = UUID.fromString(objectMapper.readTree(response).get("id").asText());

        // Update role
        UpdateRoleRequest updateReq =
                UpdateRoleRequest.builder()
                        .name("SENIOR_SUPPORT_AGENT")
                        .description("Senior Support Agent Role")
                        .build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        createdRoleId)
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("SENIOR_SUPPORT_AGENT"))
                .andExpect(jsonPath("$.description").value("Senior Support Agent Role"));

        // Delete role
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        createdRoleId)
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        assertThat(roleRepository.findById(createdRoleId)).isEmpty();
    }

    @Test
    @DisplayName("Built-in role cannot be deleted or renamed")
    void testBuiltInRoleCannotBeDeletedOrRenamed() throws Exception {
        // Try to rename built-in role
        UpdateRoleRequest updateReq = UpdateRoleRequest.builder().name("NEW_TM_NAME").build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        tenantManagerRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built_in_role"));

        // Try to delete built-in role
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        tenantManagerRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("built_in_role"));
    }

    @Test
    @DisplayName("Deleting default role cleans tenant default_role_id to null")
    void testDeleteDefaultRoleCleansTenant() throws Exception {
        Role customRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("MEMBER")
                                .builtIn(false)
                                .build());

        tenant.setDefaultRole(customRole);
        tenantRepository.save(tenant);

        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        Tenant reloadedTenant = tenantRepository.findById(tenant.getId()).orElseThrow();
        assertThat(reloadedTenant.getDefaultRole()).isNull();
    }

    @Test
    @DisplayName("Creating role with duplicate name returns 409 Conflict")
    void testCreateDuplicateRoleReturnsConflict() throws Exception {
        CreateRoleRequest req1 = CreateRoleRequest.builder().name("MODERATOR").build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                        app.getId(),
                                        tenant.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                        app.getId(),
                                        tenant.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("conflict"));
    }

    @Test
    @DisplayName("Paging 25 roles with size=10&page=2 returns 5 roles and last=true")
    void testRolesPagination25Roles() throws Exception {
        // tenant already has 2 default roles (USER, TENANT_MANAGER created during provisioning)
        // Let's add roles until we have 25 total roles for this tenant
        long existingCount =
                roleRepository
                        .findByTenantId(
                                tenant.getId(), org.springframework.data.domain.Pageable.unpaged())
                        .getTotalElements();
        for (int i = (int) existingCount; i < 25; i++) {
            roleRepository.save(
                    Role.builder()
                            .app(app)
                            .tenant(tenant)
                            .name("EXTRA_ROLE_" + String.format("%02d", i))
                            .description("Extra test role")
                            .builtIn(false)
                            .build());
        }

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                        app.getId(),
                                        tenant.getId())
                                .param("page", "2")
                                .param("size", "10")
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(5))
                .andExpect(jsonPath("$.totalElements").value(25))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    @DisplayName("Roles list with sort parameter returns 400 validation_failed")
    void testRolesListWithSortRejected() throws Exception {
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                        app.getId(),
                                        tenant.getId())
                                .param("sort", "name,desc")
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("Roles list with size=500 is capped at 100")
    void testRolesListSizeCappedAt100() throws Exception {
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                        app.getId(),
                                        tenant.getId())
                                .param("size", "500")
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }
}
