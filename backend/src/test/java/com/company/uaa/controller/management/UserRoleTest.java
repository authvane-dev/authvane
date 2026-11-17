package com.company.uaa.controller.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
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
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class UserRoleTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private PasswordService passwordService;

    private App app;
    private Tenant tenant;
    private AppManager appManager;
    private User tenantManagerUser;
    private Role tenantManagerRole;
    private Role managerAssignedRole;
    private Client consoleClient;
    private Client mobileClient;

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

        String appSlug = "userrole-app-" + suffix;
        app =
                appProvisioningService.createApp(
                        appManager.getId(), "User Role App " + suffix, appSlug);

        tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        mobileClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("mobile_" + suffix)
                                .clientType(ClientType.PUBLIC)
                                .name("Mobile App")
                                .status(ClientStatus.ACTIVE)
                                .build());

        tenantManagerRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), "TENANT_MANAGER")
                        .orElseThrow();

        managerAssignedRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("ANALYST")
                                .builtIn(false)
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
    @DisplayName(
            "Role assigned to user is reflected in next token refresh, and removed after revoke")
    void testAssignAndRevokeRoleReflectedInTokenRefresh() throws Exception {
        User regularUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("regular-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        // Regular user logs in
        AppLoginRequest loginReq = new AppLoginRequest();
        loginReq.setEmail(regularUser.getEmail());
        loginReq.setPassword("Password123!");
        loginReq.setClientId(mobileClient.getClientId());

        MvcResult loginResult =
                mockMvc.perform(
                                post("/{appSlug}/auth/login", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginReq)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse tokenResp =
                objectMapper.readValue(
                        loginResult.getResponse().getContentAsString(), TokenResponse.class);
        SignedJWT initialJwt = SignedJWT.parse(tokenResp.getAccessToken());
        List<String> initialRoles = initialJwt.getJWTClaimsSet().getStringListClaim("roles");
        assertThat(initialRoles).doesNotContain("ANALYST");

        // Assign ANALYST role
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId(),
                                        managerAssignedRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        // Refresh token
        AppRefreshRequest refreshReq = new AppRefreshRequest();
        refreshReq.setRefreshToken(tokenResp.getRefreshToken());
        refreshReq.setClientId(mobileClient.getClientId());

        MvcResult refreshResult =
                mockMvc.perform(
                                post("/{appSlug}/auth/refresh", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(refreshReq)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse refreshedResp =
                objectMapper.readValue(
                        refreshResult.getResponse().getContentAsString(), TokenResponse.class);
        SignedJWT refreshedJwt = SignedJWT.parse(refreshedResp.getAccessToken());
        List<String> refreshedRoles = refreshedJwt.getJWTClaimsSet().getStringListClaim("roles");
        assertThat(refreshedRoles).contains("ANALYST");

        // Revoke ANALYST role
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId(),
                                        managerAssignedRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        // Refresh token again
        AppRefreshRequest secondRefreshReq = new AppRefreshRequest();
        secondRefreshReq.setRefreshToken(refreshedResp.getRefreshToken());
        secondRefreshReq.setClientId(mobileClient.getClientId());

        MvcResult secondRefreshResult =
                mockMvc.perform(
                                post("/{appSlug}/auth/refresh", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(secondRefreshReq)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse secondRefreshedResp =
                objectMapper.readValue(
                        secondRefreshResult.getResponse().getContentAsString(),
                        TokenResponse.class);
        SignedJWT secondRefreshedJwt = SignedJWT.parse(secondRefreshedResp.getAccessToken());
        List<String> secondRefreshedRoles =
                secondRefreshedJwt.getJWTClaimsSet().getStringListClaim("roles");
        assertThat(secondRefreshedRoles).doesNotContain("ANALYST");
    }

    @Test
    @DisplayName(
            "TENANT_MANAGER role cannot be assigned or revoked via /users/{userId}/roles/{roleId}")
    void testTenantManagerRoleRestricted() throws Exception {
        User regularUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("test-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        // Try to assign TENANT_MANAGER role
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId(),
                                        tenantManagerRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("tenant_manager_role_restricted"));

        // Try to revoke TENANT_MANAGER role
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        tenantManagerUser.getId(),
                                        tenantManagerRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("tenant_manager_role_restricted"));
    }

    @Test
    @DisplayName("Role from another tenant cannot be assigned")
    void testCrossTenantRoleAssignmentFails() throws Exception {
        Tenant otherTenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "other-tenant", "Other Tenant", false);
        Role otherRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(otherTenant)
                                .name("OTHER_ROLE")
                                .builtIn(false)
                                .build());

        User regularUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/roles/{roleId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId(),
                                        otherRole.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNotFound());
    }
}
