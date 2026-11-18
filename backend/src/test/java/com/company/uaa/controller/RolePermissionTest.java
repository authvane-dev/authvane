package com.company.uaa.controller.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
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
class RolePermissionTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private PasswordService passwordService;

    private App app;
    private Tenant tenant;
    private AppManager appManager;
    private User tenantManagerUser;
    private Role tenantManagerRole;
    private Role customRole;
    private Permission activePermission;
    private Permission deprecatedPermission;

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

        String appSlug = "roleperm-app-" + suffix;
        app =
                appProvisioningService.createApp(
                        appManager.getId(), "Role Perm App " + suffix, appSlug);

        tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();

        tenantManagerRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), "TENANT_MANAGER")
                        .orElseThrow();

        customRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("EDITOR")
                                .builtIn(false)
                                .build());

        activePermission =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("documents:edit")
                                .groupName("Documents")
                                .status(PermissionStatus.ACTIVE)
                                .source(PermissionSource.MANUAL)
                                .build());

        deprecatedPermission =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("documents:legacy-archive")
                                .groupName("Documents")
                                .status(PermissionStatus.DEPRECATED)
                                .source(PermissionSource.MANUAL)
                                .build());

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
    @DisplayName("Assign permission to role and verify role details reflects it")
    void testAssignAndRevokePermission() throws Exception {
        // Assign permission
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}/permissions/{permissionId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId(),
                                        activePermission.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        assertThat(
                        rolePermissionRepository.existsByIdRoleIdAndIdPermissionId(
                                customRole.getId(), activePermission.getId()))
                .isTrue();

        // Get role details to verify permissions set
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions[0].name").value("documents:edit"));

        // Revoke permission
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}/permissions/{permissionId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId(),
                                        activePermission.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        assertThat(
                        rolePermissionRepository.existsByIdRoleIdAndIdPermissionId(
                                customRole.getId(), activePermission.getId()))
                .isFalse();

        // Audit events recorded
        List<AuditEvent> events = auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId());
        assertThat(events.stream().anyMatch(e -> "PERMISSION_GRANTED".equals(e.getEventType())))
                .isTrue();
        assertThat(events.stream().anyMatch(e -> "PERMISSION_REVOKED".equals(e.getEventType())))
                .isTrue();
    }

    @Test
    @DisplayName(
            "Assigning DEPRECATED permission or permission from another app returns 400 INVALID_PERMISSION")
    void testAssignInvalidPermissionFails() throws Exception {
        // Deprecated permission
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}/permissions/{permissionId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId(),
                                        deprecatedPermission.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_permission"));

        // Another app's permission
        String otherSuffix = UUID.randomUUID().toString().substring(0, 8);
        App otherApp =
                appProvisioningService.createApp(
                        appManager.getId(), "Other App " + otherSuffix, "other-app-" + otherSuffix);
        Permission otherAppPerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(otherApp)
                                .name("other:action")
                                .groupName("Other")
                                .status(PermissionStatus.ACTIVE)
                                .source(PermissionSource.MANUAL)
                                .build());

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}/permissions/{permissionId}",
                                        app.getId(),
                                        tenant.getId(),
                                        customRole.getId(),
                                        otherAppPerm.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_permission"));
    }

    @Test
    @DisplayName("Tenant Manager can read active permissions catalog but cannot create permissions")
    void testTenantManagerPermissionCatalogAccess() throws Exception {
        // TM reads catalog -> 200, only ACTIVE permissions
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/permissions", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("documents:edit"));

        // TM tries to create permission -> 403
        CreatePermissionRequest createReq =
                CreatePermissionRequest.builder()
                        .name("illegal:permission")
                        .groupName("Hack")
                        .build();

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/permissions", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());
    }
}
