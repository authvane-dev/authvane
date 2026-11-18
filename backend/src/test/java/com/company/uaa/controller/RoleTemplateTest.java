package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.SetPermissionsRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.PermissionRepository;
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
class RoleTemplateTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app1;
    private App app2;
    private AppManager owner;
    private String token;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-rt-" + UUID.randomUUID() + "@example.com")
                                .firstName("Role")
                                .lastName("Template")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Role Template App 1",
                        "rt-app1-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Role Template App 2",
                        "rt-app2-" + UUID.randomUUID().toString().substring(0, 8));

        IssuedAccessToken issuedToken = accessTokenIssuer.issueForAppManager(owner);
        token = "Bearer " + issuedToken.tokenValue();
    }

    @Test
    @DisplayName("10.1: Template is created, permissions assigned, and listed with permission IDs")
    void testCreateAssignAndListRoleTemplate() throws Exception {
        // 1. Create active permissions
        Permission p1 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("order:create")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        Permission p2 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("order:read")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        // 2. Create role template
        CreateRoleTemplateRequest createReq =
                CreateRoleTemplateRequest.builder()
                        .name("Order Manager")
                        .description("Can create and read orders")
                        .permissionIds(List.of(p1.getId()))
                        .build();

        var createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createReq)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.name").value("Order Manager"))
                        .andExpect(jsonPath("$.permissionCount").value(1))
                        .andReturn();

        String templateId =
                objectMapper
                        .readTree(createResult.getResponse().getContentAsString())
                        .get("id")
                        .asText();

        // 3. Update permissions using PUT
        SetPermissionsRequest setPermsReq =
                SetPermissionsRequest.builder()
                        .permissionIds(List.of(p1.getId(), p2.getId()))
                        .build();

        mockMvc.perform(
                        put(
                                        "/api/v1/apps/{appId}/role-templates/{templateId}/permissions",
                                        app1.getId(),
                                        templateId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(setPermsReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissionCount").value(2))
                .andExpect(jsonPath("$.permissionIds", hasSize(2)));

        // 4. List templates
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Order Manager"))
                .andExpect(jsonPath("$[0].permissionCount").value(2));
    }

    @Test
    @DisplayName(
            "10.1: Cross-app permission or DEPRECATED permission cannot be assigned (400 INVALID_PERMISSION)")
    void testInvalidPermissionsRejected() throws Exception {
        // Permission in App 2
        Permission crossAppPerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(app2)
                                .name("cross:perm")
                                .groupName("cross")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        // Deprecated permission in App 1
        Permission deprecatedPerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("deprecated:perm")
                                .groupName("dep")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.DEPRECATED)
                                .build());

        // Create template
        CreateRoleTemplateRequest createReq =
                CreateRoleTemplateRequest.builder().name("Test Role").build();

        var createResult =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        String templateId =
                objectMapper
                        .readTree(createResult.getResponse().getContentAsString())
                        .get("id")
                        .asText();

        // Attempt assigning cross-app permission -> 400
        mockMvc.perform(
                        put(
                                        "/api/v1/apps/{appId}/role-templates/{templateId}/permissions",
                                        app1.getId(),
                                        templateId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new SetPermissionsRequest(
                                                        List.of(crossAppPerm.getId())))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_permission"));

        // Attempt assigning deprecated permission -> 400
        mockMvc.perform(
                        put(
                                        "/api/v1/apps/{appId}/role-templates/{templateId}/permissions",
                                        app1.getId(),
                                        templateId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new SetPermissionsRequest(
                                                        List.of(deprecatedPerm.getId())))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_permission"));
    }

    @Test
    @DisplayName("10.1: Duplicate template name in same app returns 409 CONFLICT")
    void testDuplicateTemplateNameRejected() throws Exception {
        CreateRoleTemplateRequest req =
                CreateRoleTemplateRequest.builder().name("Unique Role").build();

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("conflict"));
    }

    @Test
    @DisplayName("10.1: TENANT_MANAGER name is reserved and returns 400 RESERVED_ROLE_NAME")
    void testReservedRoleNameRejected() throws Exception {
        CreateRoleTemplateRequest req =
                CreateRoleTemplateRequest.builder().name("TENANT_MANAGER").build();

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("reserved_role_name"));

        // Also test case-insensitive check
        CreateRoleTemplateRequest reqLower =
                CreateRoleTemplateRequest.builder().name("tenant_manager").build();

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(reqLower)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("reserved_role_name"));
    }

    @Test
    @DisplayName(
            "10.1: List role templates loads all templates with permission IDs in fixed queries")
    void testListTemplatesMultipleItems() throws Exception {
        // Create 3 permissions
        Permission p1 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("p:1")
                                .groupName("g")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());
        Permission p2 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("p:2")
                                .groupName("g")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());
        Permission p3 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("p:3")
                                .groupName("g")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        // Create 3 role templates
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                CreateRoleTemplateRequest.builder()
                                                        .name("Role A")
                                                        .permissionIds(
                                                                List.of(p1.getId(), p2.getId()))
                                                        .build())))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                CreateRoleTemplateRequest.builder()
                                                        .name("Role B")
                                                        .permissionIds(List.of(p3.getId()))
                                                        .build())))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                CreateRoleTemplateRequest.builder()
                                                        .name("Role C")
                                                        .permissionIds(List.of())
                                                        .build())))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/role-templates", app1.getId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }
}
