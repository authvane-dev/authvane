package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.UserRole;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.RoleRepository;
import com.company.uaa.repository.TenantRepository;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@IntegrationTest
@AutoConfigureMockMvc
class AppLoginTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    private AppManager manager;
    private App app;
    private Tenant tenant;
    private Client client;

    private static int ipCounter = 1;

    private RequestPostProcessor uniqueIp() {
        return req -> {
            req.setRemoteAddr(
                    "192.168." + ((ipCounter / 250) % 250) + "." + (ipCounter++ % 250 + 1));
            return req;
        };
    }

    @BeforeEach
    void setUp() {
        manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String appSlug = "login-app-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(manager.getId(), "Login App", appSlug);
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
    }

    @Test
    @DisplayName("Successful login returns tokens with roles and FDS claims")
    void testSuccessfulLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String password = "UserPassword123!";

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email(email)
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

        AppLoginRequest request =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(email)
                        .password(password)
                        .build();

        MvcResult result =
                mockMvc.perform(
                                post("/" + app.getSlug() + "/auth/login")
                                        .with(uniqueIp())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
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

        List<String> roles = jwt.getJWTClaimsSet().getStringListClaim("roles");
        assertNotNull(roles);
        assertTrue(roles.contains("MEMBER"));
    }

    @Test
    @DisplayName("Unregistered email and wrong password return identical 401 INVALID_CREDENTIALS")
    void testInvalidCredentials() throws Exception {
        String email = "known-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash(passwordService.hash("CorrectPassword123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        // 1. Wrong password
        AppLoginRequest wrongPass =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(email)
                        .password("WrongPassword123!")
                        .build();

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // 2. Unregistered email
        AppLoginRequest unknownEmail =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email("unregistered-" + UUID.randomUUID() + "@example.com")
                        .password("SomePassword123!")
                        .build();

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(unknownEmail)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    @DisplayName("Unverified, disabled and inactive tenant users return correct error codes")
    void testUserStatusErrors() throws Exception {
        String password = "Password123!";

        // PENDING_VERIFICATION
        String unverifiedEmail = "unverified-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(unverifiedEmail)
                        .passwordHash(passwordService.hash(password))
                        .status(UserStatus.PENDING_VERIFICATION)
                        .build());

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(unverifiedEmail)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_not_verified"));

        // DISABLED user
        String disabledEmail = "disabled-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(disabledEmail)
                        .passwordHash(passwordService.hash(password))
                        .status(UserStatus.DISABLED)
                        .build());

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(disabledEmail)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_disabled"));

        // User in INACTIVE tenant
        Tenant inactiveTenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "inactive-t", "Inactive Tenant", false);
        inactiveTenant.setStatus(TenantStatus.INACTIVE);
        tenantRepository.save(inactiveTenant);

        String inactiveTenantEmail = "tenant-inactive-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(inactiveTenant)
                        .email(inactiveTenantEmail)
                        .passwordHash(passwordService.hash(password))
                        .status(UserStatus.ACTIVE)
                        .build());

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(inactiveTenantEmail)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_disabled"));
    }

    @Test
    @DisplayName("Unknown client, inactive client, disallowed origin and inactive app are rejected")
    void testClientAndAppValidation() throws Exception {
        String email = "clientval-" + UUID.randomUUID() + "@example.com";
        String password = "Password123!";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash(passwordService.hash(password))
                        .status(UserStatus.ACTIVE)
                        .build());

        // Unknown client
        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId("non-existent-client")
                                                        .email(email)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_client"));

        // Inactive client
        client.setStatus(ClientStatus.INACTIVE);
        clientRepository.save(client);

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(email)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_client"));

        // Reactivate client and test unauthorized origin
        client.setStatus(ClientStatus.ACTIVE);
        clientRepository.save(client);

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .header("Origin", "https://unauthorized-domain.com")
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(email)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isForbidden());

        // Inactive app returns 404
        app.setStatus(AppStatus.DISABLED);
        appRepository.save(app);

        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client.getClientId())
                                                        .email(email)
                                                        .password(password)
                                                        .build())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    @DisplayName("Rate limits are enforced after 5 failed login attempts")
    void testRateLimiting() throws Exception {
        String email = "ratelimit-" + UUID.randomUUID() + "@example.com";
        String password = "Password123!";
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash(passwordService.hash(password))
                        .status(UserStatus.ACTIVE)
                        .build());

        AppLoginRequest badReq =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(email)
                        .password("WrongPass")
                        .build();

        // 5 failed attempts from different IPs so LOGIN_PER_IP won't trigger, testing
        // FAILED_LOGIN_PER_ACCOUNT
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(
                            post("/" + app.getSlug() + "/auth/login")
                                    .with(uniqueIp())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(badReq)))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt should be rate limited (429)
        mockMvc.perform(
                        post("/" + app.getSlug() + "/auth/login")
                                .with(uniqueIp())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(badReq)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"));
    }
}
