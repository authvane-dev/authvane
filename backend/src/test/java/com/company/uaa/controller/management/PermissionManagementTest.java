package com.company.uaa.controller.management;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class PermissionManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app;
    private AppManager owner;
    private AppManager nonMember;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-pm-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        nonMember =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("stranger-pm-" + UUID.randomUUID() + "@example.com")
                                .firstName("Stranger")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Permission Management App",
                        "perm-app-" + UUID.randomUUID().toString().substring(0, 8));
    }

    @Test
    @DisplayName("09.4: MANUAL permission can be created, updated, and deleted")
    void testManualPermissionLifecycle() throws Exception {
        String token = issuePlatformToken(owner);

        // 1. Create MANUAL permission
        CreatePermissionRequest createReq =
                CreatePermissionRequest.builder()
                        .name("billing:charge")
                        .groupName("billing")
                        .description("Charge credit cards")
                        .build();

        var createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/permissions", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createReq)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.name").value("billing:charge"))
                        .andExpect(jsonPath("$.source").value("MANUAL"))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andReturn();

        String permId =
                objectMapper
                        .readTree(createResult.getResponse().getContentAsString())
                        .get("id")
                        .asText();

        // 2. Update MANUAL permission group and description
        UpdatePermissionRequest updateReq =
                UpdatePermissionRequest.builder()
                        .groupName("payments")
                        .description("Updated description")
                        .build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/permissions/{permissionId}",
                                        app.getId(),
                                        permId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupName").value("payments"))
                .andExpect(jsonPath("$.description").value("Updated description"))
                .andExpect(jsonPath("$.name").value("billing:charge")); // Name is immutable

        // 3. Delete MANUAL permission
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/permissions/{permissionId}",
                                        app.getId(),
                                        permId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        assertFalse(permissionRepository.existsById(UUID.fromString(permId)));
    }

    @Test
    @DisplayName(
            "09.4: CODE permission cannot be updated or deleted manually (409 PERMISSION_READ_ONLY)")
    void testCodePermissionCannotBeModifiedOrDeleted() throws Exception {
        String token = issuePlatformToken(owner);

        Permission codePerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("system:code-managed")
                                .groupName("system")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        // Attempt update -> 409
        UpdatePermissionRequest updateReq =
                UpdatePermissionRequest.builder().groupName("modified").build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/permissions/{permissionId}",
                                        app.getId(),
                                        codePerm.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("permission_read_only"));

        // Attempt delete -> 409
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/permissions/{permissionId}",
                                        app.getId(),
                                        codePerm.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("permission_read_only"));

        // Entity must still exist
        assertTrue(permissionRepository.existsById(codePerm.getId()));
    }

    @Test
    @DisplayName("09.4: Permission assigned to a role cannot be deleted (409 PERMISSION_IN_USE)")
    void testPermissionInUseCannotBeDeleted() throws Exception {
        String token = issuePlatformToken(owner);

        Permission manualPerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("custom:audit")
                                .groupName("custom")
                                .source(PermissionSource.MANUAL)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .name("Tenant")
                                .slug("t-inuse-" + UUID.randomUUID().toString().substring(0, 8))
                                .build());

        Role role =
                roleRepository.save(Role.builder().app(app).tenant(tenant).name("Auditor").build());

        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role.getId(), manualPerm.getId()))
                        .app(app)
                        .role(role)
                        .permission(manualPerm)
                        .build());

        // Attempt delete -> 409
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/permissions/{permissionId}",
                                        app.getId(),
                                        manualPerm.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("permission_in_use"));

        assertTrue(permissionRepository.existsById(manualPerm.getId()));
    }

    @Test
    @DisplayName("09.4: Non-member manager cannot access permission catalog (403)")
    void testNonMemberAccessForbidden() throws Exception {
        String strangerToken = issuePlatformToken(nonMember);

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/permissions", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, strangerToken))
                .andExpect(status().isForbidden());
    }
}
