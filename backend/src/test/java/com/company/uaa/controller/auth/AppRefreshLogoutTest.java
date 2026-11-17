package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.UserRole;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.RoleRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.repository.UserRoleRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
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
class AppRefreshLogoutTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    private App appA;
    private Tenant tenantA;
    private Client clientA1;
    private Client clientA2;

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

        clientA2 =
                clientRepository.save(
                        Client.builder()
                                .app(appA)
                                .clientId(
                                        "client-a2-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Client A2")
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
    @DisplayName("Refresh returns new token pair and reflects newly assigned roles")
    void testRefreshAndRoleReflection() throws Exception {
        TokenResponse initialTokens = loginUserA(clientA1);

        // Initially no roles
        SignedJWT jwt1 = SignedJWT.parse(initialTokens.getAccessToken());
        List<String> roles1 = jwt1.getJWTClaimsSet().getStringListClaim("roles");
        assertTrue(roles1 == null || roles1.isEmpty());

        // Now assign a new role to userA
        Role newRole =
                roleRepository.save(
                        Role.builder()
                                .app(appA)
                                .tenant(tenantA)
                                .name("BILLING_ADMIN")
                                .builtIn(false)
                                .build());
        userRoleRepository.save(new UserRole(userA, newRole, tenantA));

        // Call refresh
        AppRefreshRequest refreshReq =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(initialTokens.getRefreshToken())
                        .build();

        MvcResult result =
                mockMvc.perform(
                                post("/" + appA.getSlug() + "/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(refreshReq)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andReturn();

        TokenResponse newTokens =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), TokenResponse.class);
        assertNotEquals(initialTokens.getRefreshToken(), newTokens.getRefreshToken());

        SignedJWT jwt2 = SignedJWT.parse(newTokens.getAccessToken());
        List<String> roles2 = jwt2.getJWTClaimsSet().getStringListClaim("roles");
        assertNotNull(roles2);
        assertTrue(roles2.contains("BILLING_ADMIN"));
    }

    @Test
    @DisplayName("App A refresh token is rejected at App B refresh endpoint")
    void testCrossAppRefreshRejected() throws Exception {
        TokenResponse tokens = loginUserA(clientA1);

        AppRefreshRequest refreshReq =
                AppRefreshRequest.builder()
                        .clientId(clientB.getClientId())
                        .refreshToken(tokens.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    @Test
    @DisplayName("Refresh token rotated with different client ID is rejected")
    void testClientMismatchRejected() throws Exception {
        TokenResponse tokens = loginUserA(clientA1);

        AppRefreshRequest refreshReq =
                AppRefreshRequest.builder()
                        .clientId(clientA2.getClientId()) // different client within same app
                        .refreshToken(tokens.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    @Test
    @DisplayName("Refresh is rejected after logout")
    void testLogoutRevokesSession() throws Exception {
        TokenResponse tokens = loginUserA(clientA1);

        // Perform logout
        AppRefreshRequest logoutReq =
                AppRefreshRequest.builder()
                        .clientId(clientA1.getClientId())
                        .refreshToken(tokens.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(logoutReq)))
                .andExpect(status().isNoContent());

        // Attempting to refresh should fail
        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(logoutReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }
}
