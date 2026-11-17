package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class AppRefreshReuseDetectionTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    private App appA;
    private Tenant tenantA;
    private Client clientA1;

    private App appB;
    private Tenant tenantB;
    private Client clientB;

    private User userA;
    private String userPassword = "Password123!";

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

        // App A
        String slugA = "app-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(manager.getId(), "App A", slugA);
        tenantA =
                tenantProvisioningService.createTenant(
                        appA.getId(), "default", "Default Tenant", false);

        clientA1 =
                clientRepository.save(
                        Client.builder()
                                .app(appA)
                                .clientId(
                                        "client-a1-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Client A1")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        // App B
        String slugB = "app-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(manager.getId(), "App B", slugB);
        tenantB =
                tenantProvisioningService.createTenant(
                        appB.getId(), "default", "Default Tenant", false);

        clientB =
                clientRepository.save(
                        Client.builder()
                                .app(appB)
                                .clientId(
                                        "client-b-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Client B")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        userA =
                userRepository.save(
                        User.builder()
                                .app(appA)
                                .tenant(tenantA)
                                .email("user-a-" + UUID.randomUUID() + "@example.com")
                                .firstName("User")
                                .lastName("A")
                                .passwordHash(passwordService.hash(userPassword))
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    private TokenResponse loginUserA(Client client) throws Exception {
        AppLoginRequest request =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(userA.getEmail())
                        .password(userPassword)
                        .build();

        MvcResult result =
                mockMvc.perform(
                                post("/" + appA.getSlug() + "/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk())
                        .andReturn();

        return objectMapper.readValue(
                result.getResponse().getContentAsString(), TokenResponse.class);
    }

    @Test
    @DisplayName("Reused refresh token revokes whole family over HTTP")
    void reusedRefreshTokenRevokesWholeFamilyOverHttp() throws Exception {
        // 1. POST /{appSlug}/auth/login -> get T1
        TokenResponse loginResp = loginUserA(clientA1);
        String t1 = loginResp.getRefreshToken();
        assertNotNull(t1);

        // 2. POST /{appSlug}/auth/refresh with T1 -> get T2
        AppRefreshRequest refreshReq1 =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(t1)
                        .build();

        MvcResult result2 =
                mockMvc.perform(
                                post("/" + appA.getSlug() + "/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(refreshReq1)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse refreshResp1 =
                objectMapper.readValue(
                        result2.getResponse().getContentAsString(), TokenResponse.class);
        String t2 = refreshResp1.getRefreshToken();
        assertNotNull(t2);
        assertNotEquals(t1, t2);

        // 3. Re-refresh with T1 -> 401, code = invalid_grant
        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // 4. Refresh with T2 -> 401, code = invalid_grant
        AppRefreshRequest refreshReq2 =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(t2)
                        .build();

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq2)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // 5. All rows in token family have revoked_reason = REUSE_DETECTED
        List<RefreshToken> tokens = refreshTokenRepository.findAll();
        List<RefreshToken> userTokens =
                tokens.stream()
                        .filter(
                                t ->
                                        t.getUser() != null
                                                && t.getUser().getId().equals(userA.getId()))
                        .toList();
        assertFalse(userTokens.isEmpty());
        for (RefreshToken rt : userTokens) {
            assertEquals(RevocationReason.REUSE_DETECTED, rt.getRevokedReason());
            assertNotNull(rt.getRevokedAt());
        }

        // 6. audit_events table contains a row with event_type = REFRESH_TOKEN_REUSE_DETECTED
        List<AuditEvent> auditEvents =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(appA.getId());
        boolean hasReuseAudit =
                auditEvents.stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.REFRESH_TOKEN_REUSE_DETECTED
                                                .name()
                                                .equals(e.getEventType()));
        assertTrue(
                hasReuseAudit,
                "Expected an audit event with event_type REFRESH_TOKEN_REUSE_DETECTED");
    }

    @Test
    @DisplayName("Refresh at another app endpoint does not consume token")
    void refreshAtAnotherAppEndpointDoesNotConsumeToken() throws Exception {
        TokenResponse loginResp = loginUserA(clientA1);
        String t1 = loginResp.getRefreshToken();

        // Send App A token to App B refresh endpoint with Client B -> 401
        AppRefreshRequest refreshReqB =
                AppRefreshRequest.builder()
                        .clientId(clientB.getClientId())
                        .refreshToken(t1)
                        .build();

        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReqB)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // Successfully refresh same token at App A endpoint
        AppRefreshRequest refreshReqA =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(t1)
                        .build();

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReqA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("Disabled user revocation is persisted")
    void disabledUserRevocationIsPersisted() throws Exception {
        TokenResponse loginResp = loginUserA(clientA1);
        String t1 = loginResp.getRefreshToken();

        // Set user status to DISABLED
        userA.setStatus(UserStatus.DISABLED);
        userRepository.saveAndFlush(userA);

        AppRefreshRequest refreshReq =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(t1)
                        .build();

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        List<RefreshToken> tokens = refreshTokenRepository.findAll();
        List<RefreshToken> userTokens =
                tokens.stream()
                        .filter(
                                t ->
                                        t.getUser() != null
                                                && t.getUser().getId().equals(userA.getId()))
                        .toList();
        assertFalse(userTokens.isEmpty());
        for (RefreshToken rt : userTokens) {
            assertEquals(RevocationReason.ACCOUNT_DISABLED, rt.getRevokedReason());
            assertNotNull(rt.getRevokedAt());
        }
    }
}
