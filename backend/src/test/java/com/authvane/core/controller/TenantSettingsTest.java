package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.dto.UpdateTenantSettingsRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IssuedAccessToken;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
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
class TenantSettingsTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app;
    private Tenant tenantA;
    private Tenant tenantB;
    private Role tmRoleA;
    private Role memberRoleA;
    private User tenantManagerA;
    private String tenantManagerTokenA;
    private Client consoleClient;

    @BeforeEach
    void setUp() {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "settings-app-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(manager.getId(), "Settings App", slug);

        tenantA =
                tenantProvisioningService.createTenant(app.getId(), "tenant-a", "Tenant A", false);
        tenantB =
                tenantProvisioningService.createTenant(app.getId(), "tenant-b", "Tenant B", false);

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();

        tmRoleA =
                roleRepository
                        .findByTenantIdAndName(tenantA.getId(), "TENANT_MANAGER")
                        .orElseThrow();

        memberRoleA =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenantA)
                                .name("STAFF")
                                .description("Staff Member")
                                .builtIn(false)
                                .build());

        tenantManagerA =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenantA)
                                .email("tm-a-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("TmPass123!"))
                                .firstName("Tenant")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        userRoleRepository.save(new UserRole(tenantManagerA, tmRoleA, tenantA));

        IssuedAccessToken tmJwt =
                accessTokenIssuer.issueForUser(
                        tenantManagerA, app, tenantA, consoleClient, List.of(tmRoleA.getName()));
        tenantManagerTokenA = "Bearer " + tmJwt.tokenValue();
    }

    @Test
    @DisplayName(
            "Tenant Manager updates self-registration settings and default role for their tenant")
    void testTenantManagerUpdatesSettings() throws Exception {
        assertFalse(tenantA.isSelfRegistrationEnabled());
        assertNull(tenantA.getDefaultRole());

        UpdateTenantSettingsRequest req =
                UpdateTenantSettingsRequest.builder()
                        .selfRegistrationEnabled(true)
                        .defaultRoleId(memberRoleA.getId())
                        .build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/settings",
                                        app.getId(),
                                        tenantA.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerTokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selfRegistrationEnabled").value(true))
                .andExpect(jsonPath("$.defaultRoleId").value(memberRoleA.getId().toString()));

        Tenant refreshed = tenantRepository.findById(tenantA.getId()).orElseThrow();
        assertTrue(refreshed.isSelfRegistrationEnabled());
        assertNotNull(refreshed.getDefaultRole());
        assertEquals(memberRoleA.getId(), refreshed.getDefaultRole().getId());
    }

    @Test
    @DisplayName("Tenant Manager cannot update settings of another tenant")
    void testTenantManagerCannotUpdateAnotherTenant() throws Exception {
        UpdateTenantSettingsRequest req =
                UpdateTenantSettingsRequest.builder().selfRegistrationEnabled(true).build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/settings",
                                        app.getId(),
                                        tenantB.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerTokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TENANT_MANAGER role cannot be set as default role")
    void testTenantManagerRoleCannotBeDefaultRole() throws Exception {
        UpdateTenantSettingsRequest req =
                UpdateTenantSettingsRequest.builder()
                        .selfRegistrationEnabled(true)
                        .defaultRoleId(tmRoleA.getId())
                        .build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/settings",
                                        app.getId(),
                                        tenantA.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerTokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_default_role"));
    }
}
