package com.company.uaa.controller.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.client.ClientManagementService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class RolePermissionResolutionTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private ClientManagementService clientManagementService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    private App app1;
    private App app2;
    private AppManager owner;
    private String client1Id;
    private String client1Secret;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-res-" + UUID.randomUUID() + "@example.com")
                                .firstName("Resolution")
                                .lastName("Tester")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Resolution App 1",
                        "res-app1-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Resolution App 2",
                        "res-app2-" + UUID.randomUUID().toString().substring(0, 8));

        var client =
                clientManagementService.createClient(
                        app1.getId(),
                        owner.getId(),
                        new CreateClientRequest("Service", ClientType.CONFIDENTIAL, null));
        client1Id = client.getClientId();
        client1Secret = client.getClientSecret();
    }

    private String basicAuth(String clientId, String secret) {
        String raw = clientId + ":" + secret;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "09.3: Resolves active permissions for multiple roles accurately, excludes other apps and deprecated perms")
    void testRolePermissionResolution() throws Exception {
        Tenant tenant1 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .name("Tenant 1")
                                .slug("t1-" + UUID.randomUUID().toString().substring(0, 8))
                                .build());

        Tenant tenant2 =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app2)
                                .name("Tenant 2")
                                .slug("t2-" + UUID.randomUUID().toString().substring(0, 8))
                                .build());

        // Permissions for App 1
        Permission pActive1 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("user:read")
                                .groupName("users")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        Permission pActive2 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("user:write")
                                .groupName("users")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        Permission pDeprecated =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("user:legacy")
                                .groupName("users")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.DEPRECATED)
                                .build());

        // Roles in App 1
        Role role1 =
                roleRepository.save(
                        Role.builder().app(app1).tenant(tenant1).name("Reader").build());

        Role role2 =
                roleRepository.save(Role.builder().app(app1).tenant(tenant1).name("Admin").build());

        Role roleEmpty =
                roleRepository.save(Role.builder().app(app1).tenant(tenant1).name("Empty").build());

        // Role in App 2 (cross-app)
        Role roleApp2 =
                roleRepository.save(
                        Role.builder().app(app2).tenant(tenant2).name("App2 Role").build());

        // Assign permissions
        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role1.getId(), pActive1.getId()))
                        .app(app1)
                        .role(role1)
                        .permission(pActive1)
                        .build());

        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role2.getId(), pActive1.getId()))
                        .app(app1)
                        .role(role2)
                        .permission(pActive1)
                        .build());

        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role2.getId(), pActive2.getId()))
                        .app(app1)
                        .role(role2)
                        .permission(pActive2)
                        .build());

        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role2.getId(), pDeprecated.getId()))
                        .app(app1)
                        .role(role2)
                        .permission(pDeprecated)
                        .build());

        String requestedRoleIds =
                String.join(
                        ",",
                        role1.getId().toString(),
                        role2.getId().toString(),
                        roleEmpty.getId().toString(),
                        roleApp2.getId().toString(),
                        UUID.randomUUID().toString() // non-existent role
                        );

        var result =
                mockMvc.perform(
                                get("/{appSlug}/service/role-permissions", app1.getSlug())
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                basicAuth(client1Id, client1Secret))
                                        .param("roleIds", requestedRoleIds))
                        .andExpect(status().isOk())
                        .andReturn();

        Map<String, List<String>> map =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), new TypeReference<>() {});

        // role1 has ["user:read"]
        assertEquals(List.of("user:read"), map.get(role1.getId().toString()));

        // role2 has ["user:read", "user:write"], NOT "user:legacy" (deprecated)
        List<String> role2Perms = map.get(role2.getId().toString());
        assertNotNull(role2Perms);
        assertEquals(2, role2Perms.size());
        assertTrue(role2Perms.contains("user:read"));
        assertTrue(role2Perms.contains("user:write"));
        assertFalse(role2Perms.contains("user:legacy"));

        // roleEmpty has []
        assertEquals(Collections.emptyList(), map.get(roleEmpty.getId().toString()));

        // roleApp2 must NOT be present
        assertFalse(map.containsKey(roleApp2.getId().toString()));
    }

    @Test
    @DisplayName("09.3: 100 role IDs are queried in a single call successfully")
    void test100RoleIdsQuery() throws Exception {
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app1)
                                .name("Tenant")
                                .slug("t-100-" + UUID.randomUUID().toString().substring(0, 8))
                                .build());

        List<Role> roles = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            roles.add(Role.builder().app(app1).tenant(tenant).name("Role-" + i).build());
        }
        roleRepository.saveAll(roles);

        String roleIdsParam =
                roles.stream().map(r -> r.getId().toString()).collect(Collectors.joining(","));

        var result =
                mockMvc.perform(
                                get("/{appSlug}/service/role-permissions", app1.getSlug())
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                basicAuth(client1Id, client1Secret))
                                        .param("roleIds", roleIdsParam))
                        .andExpect(status().isOk())
                        .andReturn();

        Map<String, List<String>> map =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), new TypeReference<>() {});

        assertEquals(100, map.size());
    }
}
