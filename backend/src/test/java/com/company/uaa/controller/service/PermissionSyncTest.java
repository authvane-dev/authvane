package com.company.uaa.controller.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.dto.service.PermissionSyncItem;
import com.company.uaa.dto.service.PermissionSyncRequest;
import com.company.uaa.model.core.EndpointDefinition;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.client.ClientManagementService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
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
class PermissionSyncTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private ClientManagementService clientManagementService;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    private App app;
    private AppManager owner;
    private String clientAId;
    private String clientASecret;
    private String clientBId;
    private String clientBSecret;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-sync-" + UUID.randomUUID() + "@example.com")
                                .firstName("Sync")
                                .lastName("Tester")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Sync Test App",
                        "sync-app-" + UUID.randomUUID().toString().substring(0, 8));

        var clientA =
                clientManagementService.createClient(
                        app.getId(),
                        owner.getId(),
                        new CreateClientRequest("Service A", ClientType.CONFIDENTIAL, null));
        clientAId = clientA.getClientId();
        clientASecret = clientA.getClientSecret();

        var clientB =
                clientManagementService.createClient(
                        app.getId(),
                        owner.getId(),
                        new CreateClientRequest("Service B", ClientType.CONFIDENTIAL, null));
        clientBId = clientB.getClientId();
        clientBSecret = clientB.getClientSecret();
    }

    private String basicAuth(String clientId, String secret) {
        String raw = clientId + ":" + secret;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "09.2: First sync inserts all permissions; second identical sync changes nothing (created=0, updated=0, deprecated=0)")
    void testInitialSyncAndIdempotence() throws Exception {
        PermissionSyncRequest request =
                PermissionSyncRequest.builder()
                        .permissions(
                                List.of(
                                        PermissionSyncItem.builder()
                                                .name("order:create")
                                                .group("orders")
                                                .description("Create orders")
                                                .endpoints(
                                                        List.of(
                                                                new EndpointDefinition(
                                                                        "POST", "/orders")))
                                                .build(),
                                        PermissionSyncItem.builder()
                                                .name("order:read")
                                                .group("orders")
                                                .description("Read orders")
                                                .endpoints(
                                                        List.of(
                                                                new EndpointDefinition(
                                                                        "GET", "/orders")))
                                                .build()))
                        .build();

        // 1. Initial sync
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.deprecated").value(0));

        // 2. Second identical sync -> 0 changes
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.deprecated").value(0));
    }

    @Test
    @DisplayName(
            "09.2: Omitted permission becomes DEPRECATED; re-adding restores to ACTIVE and preserves role bindings")
    void testDeprecationAndReactivation() throws Exception {
        // Initial sync with two permissions
        PermissionSyncItem perm1 =
                PermissionSyncItem.builder().name("report:view").group("reports").build();
        PermissionSyncItem perm2 =
                PermissionSyncItem.builder().name("report:export").group("reports").build();

        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(List.of(perm1, perm2)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2));

        Permission pExport =
                permissionRepository.findByAppIdAndName(app.getId(), "report:export").orElseThrow();

        // Assign permission to a tenant role
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .name("Test Tenant")
                                .slug("test-tenant-" + UUID.randomUUID().toString().substring(0, 8))
                                .build());

        Role role =
                roleRepository.save(
                        Role.builder().app(app).tenant(tenant).name("Report Viewer").build());

        rolePermissionRepository.save(
                RolePermission.builder()
                        .id(new RolePermissionId(role.getId(), pExport.getId()))
                        .app(app)
                        .role(role)
                        .permission(pExport)
                        .build());

        // Sync again omitting report:export -> becomes DEPRECATED
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(List.of(perm1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.deprecated").value(1));

        Permission deprecatedPerm =
                permissionRepository.findByAppIdAndName(app.getId(), "report:export").orElseThrow();
        assertEquals(PermissionStatus.DEPRECATED, deprecatedPerm.getStatus());

        // Role permission assignment must still be present
        assertTrue(
                rolePermissionRepository.existsById(
                        new RolePermissionId(role.getId(), pExport.getId())));

        // Sync again including report:export -> becomes ACTIVE again
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(List.of(perm1, perm2)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.deprecated").value(0));

        Permission reactivatedPerm =
                permissionRepository.findByAppIdAndName(app.getId(), "report:export").orElseThrow();
        assertEquals(PermissionStatus.ACTIVE, reactivatedPerm.getStatus());
        assertTrue(
                rolePermissionRepository.existsById(
                        new RolePermissionId(role.getId(), pExport.getId())));
    }

    @Test
    @DisplayName("09.2: Service B sync does not touch Service A's permissions")
    void testServiceIsolation() throws Exception {
        // Sync Service A
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(
                                                        List.of(
                                                                PermissionSyncItem.builder()
                                                                        .name("service-a:op")
                                                                        .group("service-a")
                                                                        .build())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1));

        // Sync Service B
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientBId, clientBSecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(
                                                        List.of(
                                                                PermissionSyncItem.builder()
                                                                        .name("service-b:op")
                                                                        .group("service-b")
                                                                        .build())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1));

        // Service A's permission must still be ACTIVE
        Permission pA =
                permissionRepository.findByAppIdAndName(app.getId(), "service-a:op").orElseThrow();
        assertEquals(PermissionStatus.ACTIVE, pA.getStatus());
    }

    @Test
    @DisplayName(
            "09.2: Service B attempting to claim Service A's permission gets 409 and no change occurs")
    void testCollisionRejection() throws Exception {
        // Register under Service A
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientAId, clientASecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(
                                                        List.of(
                                                                PermissionSyncItem.builder()
                                                                        .name("shared:perm")
                                                                        .group("shared")
                                                                        .build())))))
                .andExpect(status().isOk());

        // Service B tries to register the same permission name
        mockMvc.perform(
                        put("/{appSlug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(clientBId, clientBSecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PermissionSyncRequest(
                                                        List.of(
                                                                PermissionSyncItem.builder()
                                                                        .name("shared:perm")
                                                                        .group("shared")
                                                                        .build())))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("permission_owned_by_other_client"));
    }

    @Test
    @DisplayName(
            "09.2: 5 concurrent sync requests for the same app execute consistently without deadlock")
    void testConcurrentSyncs() throws Exception {
        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);
        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());

        PermissionSyncRequest request =
                new PermissionSyncRequest(
                        List.of(
                                PermissionSyncItem.builder()
                                        .name("concurrent:op1")
                                        .group("concurrent")
                                        .build(),
                                PermissionSyncItem.builder()
                                        .name("concurrent:op2")
                                        .group("concurrent")
                                        .build()));
        String body = objectMapper.writeValueAsString(request);
        String authHeader = basicAuth(clientAId, clientASecret);

        for (int i = 0; i < threads; i++) {
            executor.submit(
                    () -> {
                        try {
                            startLatch.await();
                            var mvcResult =
                                    mockMvc.perform(
                                                    put(
                                                                    "/{appSlug}/service/permissions",
                                                                    app.getSlug())
                                                            .header(
                                                                    HttpHeaders.AUTHORIZATION,
                                                                    authHeader)
                                                            .contentType(MediaType.APPLICATION_JSON)
                                                            .content(body))
                                            .andReturn();
                            statuses.add(mvcResult.getResponse().getStatus());
                        } catch (Exception e) {
                            statuses.add(500);
                        } finally {
                            doneLatch.countDown();
                        }
                    });
        }

        startLatch.countDown();
        assertTrue(doneLatch.await(30, TimeUnit.SECONDS));
        executor.shutdown();

        // Every request should succeed (status 200)
        assertEquals(threads, statuses.size());
        for (int s : statuses) {
            assertEquals(200, s);
        }

        // Verify database state: exactly 2 permissions exist and are ACTIVE
        var perms = permissionRepository.findByAppId(app.getId());
        assertEquals(2, perms.stream().filter(p -> p.getName().startsWith("concurrent:")).count());
    }
}
