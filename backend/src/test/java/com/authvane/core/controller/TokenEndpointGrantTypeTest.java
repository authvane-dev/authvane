package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@IntegrationTest
@AutoConfigureMockMvc
class TokenEndpointGrantTypeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private PasswordService passwordService;

    private App app;
    private Tenant tenant;
    private Client client;
    private User user;
    private final String password = "UserPassword123!";
    private static int ipCounter = 1;

    private RequestPostProcessor uniqueIp() {
        return req -> {
            req.setRemoteAddr(
                    "192.169." + ((ipCounter / 250) % 250) + "." + (ipCounter++ % 250 + 1));
            return req;
        };
    }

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

        String appSlug = "token-app-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(manager.getId(), "Token App", appSlug);
        tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "pub-client-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());

        user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("Test")
                                .lastName("User")
                                .passwordHash(passwordService.hash(password))
                                .status(UserStatus.ACTIVE)
                                .build());

        Role memberRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("MEMBER")
                                .builtIn(false)
                                .build());
        userRoleRepository.save(new UserRole(user, memberRole, tenant));
    }

    @Test
    @DisplayName("password grant issues access and refresh tokens matching /auth/login")
    void testPasswordGrantSuccess() throws Exception {
        Map<String, Object> body =
                Map.of(
                        "grantType",
                        "password",
                        "clientId",
                        client.getClientId(),
                        "email",
                        user.getEmail(),
                        "password",
                        password);

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + app.getSlug() + "/auth/token")
                                        .with(uniqueIp())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(body)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresIn").value(600))
                        .andReturn();

        TokenResponse response =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), TokenResponse.class);
        SignedJWT jwt = SignedJWT.parse(response.getAccessToken());
        assertEquals(user.getId().toString(), jwt.getJWTClaimsSet().getSubject());
        assertEquals(client.getClientId(), jwt.getJWTClaimsSet().getStringClaim("client_id"));
        assertEquals(app.getId().toString(), jwt.getJWTClaimsSet().getStringClaim("app_id"));
        assertEquals(tenant.getId().toString(), jwt.getJWTClaimsSet().getStringClaim("tenant_id"));
        assertTrue(jwt.getJWTClaimsSet().getStringListClaim("roles").contains("MEMBER"));

        var loginEvent =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId()).stream()
                        .filter(
                                e ->
                                        AuditEventType.LOGIN_SUCCEEDED
                                                .name()
                                                .equals(e.getEventType()))
                        .findFirst()
                        .orElseThrow();
        assertEquals("PASSWORD", loginEvent.getDetails().get("method"));
    }

    @Test
    @DisplayName("password grant with wrong password returns 401 invalid_credentials")
    void testPasswordGrantInvalidCredentials() throws Exception {
        Map<String, Object> body =
                Map.of(
                        "grantType",
                        "password",
                        "clientId",
                        client.getClientId(),
                        "email",
                        user.getEmail(),
                        "password",
                        "WrongPassword123!");

        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    @DisplayName("refresh_token grant rotates refresh token and detects reuse")
    void testRefreshTokenGrantAndReuseDetection() throws Exception {
        Map<String, Object> loginBody =
                Map.of(
                        "grantType",
                        "password",
                        "clientId",
                        client.getClientId(),
                        "email",
                        user.getEmail(),
                        "password",
                        password);

        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/" + app.getSlug() + "/auth/token")
                                        .with(uniqueIp())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginBody)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse initialTokens =
                objectMapper.readValue(
                        loginResult.getResponse().getContentAsString(), TokenResponse.class);

        Map<String, Object> refreshBody =
                Map.of(
                        "grantType",
                        "refresh_token",
                        "clientId",
                        client.getClientId(),
                        "refreshToken",
                        initialTokens.getRefreshToken());

        MvcResult refreshResult =
                mockMvc.perform(
                                post("/v1/" + app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(refreshBody)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andReturn();

        TokenResponse rotatedTokens =
                objectMapper.readValue(
                        refreshResult.getResponse().getContentAsString(), TokenResponse.class);
        assertNotEquals(initialTokens.getRefreshToken(), rotatedTokens.getRefreshToken());

        // Reusing initial refresh token fails with 401 invalid_grant
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshBody)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    @Test
    @DisplayName("Missing or unknown grantType returns 400 unsupported_grant_type")
    void testUnsupportedOrMissingGrantType() throws Exception {
        // Missing grantType
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId",
                                                        client.getClientId(),
                                                        "email",
                                                        user.getEmail(),
                                                        "password",
                                                        password))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_grant_type"));

        // Unknown grantType
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType",
                                                        "client_credentials",
                                                        "clientId",
                                                        client.getClientId()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_grant_type"));

        // Blank grantType
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType",
                                                        "",
                                                        "clientId",
                                                        client.getClientId()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("unsupported_grant_type"));
    }

    @Test
    @DisplayName("Known grant missing required fields returns 400 validation_failed")
    void testMissingFieldsForKnownGrantReturnsValidationFailed() throws Exception {
        // password grant missing email and password (even if refreshToken is supplied)
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType",
                                                        "password",
                                                        "clientId",
                                                        client.getClientId(),
                                                        "refreshToken",
                                                        "some-token"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // refresh_token grant missing refreshToken (even if email/password are supplied)
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "grantType",
                                                        "refresh_token",
                                                        "clientId",
                                                        client.getClientId(),
                                                        "email",
                                                        user.getEmail(),
                                                        "password",
                                                        password))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("Removed /auth/login and /auth/refresh endpoints return 404")
    void testRemovedLoginAndRefreshReturn404() throws Exception {
        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId",
                                                        client.getClientId(),
                                                        "email",
                                                        user.getEmail(),
                                                        "password",
                                                        password))))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "clientId",
                                                        client.getClientId(),
                                                        "refreshToken",
                                                        "some-token"))))
                .andExpect(status().isNotFound());
    }
}
