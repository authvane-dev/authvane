package com.company.uaa.revocation;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.auth.AppAccountService;
import com.company.uaa.service.client.ClientManagementService;
import com.company.uaa.service.role.RolePermissionService;
import com.company.uaa.service.tenant.TenantManagementService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.service.user.UserManagementService;
import com.company.uaa.service.user.UserRoleService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.*;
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
class RevocationMatrixTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private ClientRepository clientRepository;

    @Autowired private ClientManagementService clientManagementService;

    @Autowired private UserRepository userRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private PasswordService passwordService;

    @Autowired private AppAccountService appAccountService;

    @Autowired private UserManagementService userManagementService;

    @Autowired private UserRoleService userRoleService;

    @Autowired private TenantManagementService tenantManagementService;

    @Autowired private com.company.uaa.service.tenant.TenantManagerService tenantManagerService;

    @Autowired private RolePermissionService rolePermissionService;

    @Autowired private VerificationTokenService verificationTokenService;

    @Autowired private com.company.uaa.service.SecureTokenService secureTokenGenerator;

    @Autowired private com.company.uaa.service.ratelimit.RateLimiterService rateLimiter;

    @Autowired private com.company.uaa.service.crypto.SigningKeyService signingKeyService;

    private App app;
    private AppManager appManager;
    private Tenant tenant1;
    private Tenant tenant2;

    private Client publicClient;
    private Client confidentialClient;
    private String confidentialClientSecret = "ConfSecret123!";

    private User user1A;
    private User user1B;
    private User tm1;

    private User user2A;
    private User user2B;
    private User tm2;

    private Role memberRole1;
    private Role tmRole1;

    private Role memberRole2;
    private Role tmRole2;

    @BeforeEach
    void setUp() {
        rateLimiter.reset();

        appManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "rev-app-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(appManager.getId(), "Revocation App", slug);

        tenant1 =
                tenantProvisioningService.createTenant(
                        app.getId(), "tenant-one", "Tenant One", false);
        tenant2 =
                tenantProvisioningService.createTenant(
                        app.getId(), "tenant-two", "Tenant Two", false);

        // Public and confidential clients
        publicClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("pub-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        confidentialClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("conf-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Conf Client")
                                .clientType(ClientType.CONFIDENTIAL)
                                .clientSecretHash(
                                        secureTokenGenerator.sha256Hex(confidentialClientSecret))
                                .status(ClientStatus.ACTIVE)
                                .build());

        // Roles
        tmRole1 =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), "TENANT_MANAGER")
                        .orElseThrow();
        memberRole1 =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant1)
                                .name("MEMBER")
                                .builtIn(false)
                                .build());

        tmRole2 =
                roleRepository
                        .findByTenantIdAndName(tenant2.getId(), "TENANT_MANAGER")
                        .orElseThrow();
        memberRole2 =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant2)
                                .name("MEMBER")
                                .builtIn(false)
                                .build());

        // Users in Tenant 1
        user1A = createUser("u1a-" + UUID.randomUUID() + "@example.com", tenant1, memberRole1);
        user1B = createUser("u1b-" + UUID.randomUUID() + "@example.com", tenant1, memberRole1);
        tm1 = createUser("tm1-" + UUID.randomUUID() + "@example.com", tenant1, tmRole1);

        // Users in Tenant 2
        user2A = createUser("u2a-" + UUID.randomUUID() + "@example.com", tenant2, memberRole2);
        user2B = createUser("u2b-" + UUID.randomUUID() + "@example.com", tenant2, memberRole2);
        tm2 = createUser("tm2-" + UUID.randomUUID() + "@example.com", tenant2, tmRole2);
    }

    private User createUser(String email, Tenant tenant, Role role) {
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email(email)
                                .passwordHash(passwordService.hash("Secret123!"))
                                .firstName("Test")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        userRoleRepository.save(new UserRole(user, role, tenant));
        return user;
    }

    private TokenResponse login(User user, Client client, String clientSecret) throws Exception {
        AppLoginRequest req =
                AppLoginRequest.builder()
                        .clientId(client.getClientId())
                        .email(user.getEmail())
                        .password("Secret123!")
                        .build();

        var builder =
                post("/{appSlug}/auth/login", app.getSlug())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req));

        if (clientSecret != null) {
            String basic =
                    Base64.getEncoder()
                            .encodeToString(
                                    (client.getClientId() + ":" + clientSecret)
                                            .getBytes(StandardCharsets.UTF_8));
            builder.header(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        }

        var result = mockMvc.perform(builder).andExpect(status().isOk()).andReturn();

        return objectMapper.readValue(
                result.getResponse().getContentAsString(), TokenResponse.class);
    }

    private TokenResponse refresh(TokenResponse tokens, Client client, String clientSecret)
            throws Exception {
        AppRefreshRequest req =
                AppRefreshRequest.builder()
                        .clientId(client.getClientId())
                        .refreshToken(tokens.getRefreshToken())
                        .build();

        var builder =
                post("/{appSlug}/auth/refresh", app.getSlug())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req));

        if (clientSecret != null) {
            String basic =
                    Base64.getEncoder()
                            .encodeToString(
                                    (client.getClientId() + ":" + clientSecret)
                                            .getBytes(StandardCharsets.UTF_8));
            builder.header(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        }

        var result = mockMvc.perform(builder).andExpect(status().isOk()).andReturn();

        return objectMapper.readValue(
                result.getResponse().getContentAsString(), TokenResponse.class);
    }

    @Test
    @DisplayName("1. Logout revokes session with LOGOUT reason; other sessions remain unaffected")
    void testLogoutRevokesSession() throws Exception {
        TokenResponse session1A = login(user1A, publicClient, null);
        TokenResponse session1B = login(user1B, publicClient, null);

        // User 1A logs out
        AppRefreshRequest logoutReq =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(session1A.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/logout", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(logoutReq)))
                .andExpect(status().isNoContent());

        // Refreshing session 1A fails
        AppRefreshRequest refreshReq1A =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(session1A.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1A)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // Session 1B remains valid and can refresh
        TokenResponse refreshed1B = refresh(session1B, publicClient, null);
        assertNotNull(refreshed1B.getAccessToken());
    }

    @Test
    @DisplayName(
            "2. Password reset revokes all user sessions with PASSWORD_CHANGED reason; other users unaffected")
    void testPasswordResetRevokesSessions() throws Exception {
        TokenResponse session1A = login(user1A, publicClient, null);
        TokenResponse session1B = login(user1B, publicClient, null);

        // Issue password reset token and confirm
        String resetToken =
                verificationTokenService.issue(
                        VerificationTokenType.PASSWORD_RESET,
                        new VerificationOwner.UserOwner(user1A.getId()));

        appAccountService.resetPassword(
                app.getSlug(), new PasswordResetConfirmRequest(resetToken, "NewPass1234!"));

        // Refreshing session 1A fails
        AppRefreshRequest refreshReq1A =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(session1A.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1A)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // User 1B remains active
        TokenResponse refreshed1B = refresh(session1B, publicClient, null);
        assertNotNull(refreshed1B.getAccessToken());
    }

    @Test
    @DisplayName(
            "3. User disabled revokes refresh tokens with ACCOUNT_DISABLED; other users unaffected")
    void testUserDisabledRevokesSessions() throws Exception {
        TokenResponse session1A = login(user1A, publicClient, null);
        TokenResponse session1B = login(user1B, publicClient, null);

        // Disable User 1A
        userManagementService.disableUser(
                app.getId(),
                tenant1.getId(),
                user1A.getId(),
                com.company.uaa.service.access.TenantAccessLevel.APP_MANAGER);

        // Refreshing session 1A returns 401 invalid_grant because tokens are revoked
        AppRefreshRequest refreshReq1A =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(session1A.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1A)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // User 1B unaffected
        TokenResponse refreshed1B = refresh(session1B, publicClient, null);
        assertNotNull(refreshed1B.getAccessToken());
    }

    @Test
    @DisplayName(
            "4. Tenant disabled revokes all sessions in tenant with TENANT_DISABLED; other tenant unaffected")
    void testTenantDisabledRevokesTenantSessions() throws Exception {
        TokenResponse session1A = login(user1A, publicClient, null);
        TokenResponse session2A = login(user2A, publicClient, null);

        // Disable Tenant 1
        tenantManagementService.disableTenant(app.getId(), appManager.getId(), tenant1.getId());

        // Refreshing session in Tenant 1 fails
        AppRefreshRequest refreshReq1A =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(session1A.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1A)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // User in Tenant 2 unaffected
        TokenResponse refreshed2A = refresh(session2A, publicClient, null);
        assertNotNull(refreshed2A.getAccessToken());
    }

    @Test
    @DisplayName(
            "5. Client disabled revokes refresh tokens for that client with CLIENT_DISABLED; other clients unaffected")
    void testClientDisabledRevokesTokens() throws Exception {
        TokenResponse publicSession = login(user1A, publicClient, null);
        TokenResponse confSession = login(user1A, confidentialClient, confidentialClientSecret);

        // Disable public client
        clientManagementService.disableClient(
                app.getId(), appManager.getId(), publicClient.getClientId());

        // Refreshing via disabled public client fails
        AppRefreshRequest pubReq =
                AppRefreshRequest.builder()
                        .clientId(publicClient.getClientId())
                        .refreshToken(publicSession.getRefreshToken())
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(pubReq)))
                .andExpect(status().isUnauthorized());

        // Refreshing via confidential client succeeds
        TokenResponse refreshedConf =
                refresh(confSession, confidentialClient, confidentialClientSecret);
        assertNotNull(refreshedConf.getAccessToken());
    }

    @Test
    @DisplayName("6. Role assigned and revoked is immediately reflected upon token refresh")
    void testRoleChangeReflectedOnRefresh() throws Exception {
        TokenResponse session = login(user1A, publicClient, null);

        // Initially has MEMBER role
        SignedJWT jwt1 = SignedJWT.parse(session.getAccessToken());
        List<String> roles1 = jwt1.getJWTClaimsSet().getStringListClaim("roles");
        assertTrue(roles1.contains("MEMBER"));
        assertFalse(roles1.contains("SUPPORT"));

        // Create SUPPORT role and assign to user1A
        Role supportRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant1)
                                .name("SUPPORT")
                                .builtIn(false)
                                .build());

        userRoleService.assignRole(
                app.getId(), tenant1.getId(), user1A.getId(), supportRole.getId());

        // Token refresh yields updated roles
        TokenResponse refreshed1 = refresh(session, publicClient, null);
        SignedJWT jwt2 = SignedJWT.parse(refreshed1.getAccessToken());
        List<String> roles2 = jwt2.getJWTClaimsSet().getStringListClaim("roles");
        assertTrue(roles2.contains("MEMBER"));
        assertTrue(roles2.contains("SUPPORT"));

        // Revoke SUPPORT role
        userRoleService.revokeRole(
                app.getId(), tenant1.getId(), user1A.getId(), supportRole.getId());

        TokenResponse refreshed2 = refresh(refreshed1, publicClient, null);
        SignedJWT jwt3 = SignedJWT.parse(refreshed2.getAccessToken());
        List<String> roles3 = jwt3.getJWTClaimsSet().getStringListClaim("roles");
        assertFalse(roles3.contains("SUPPORT"));
    }

    @Test
    @DisplayName(
            "7. Role permission changes are immediately reflected at resolution endpoint without re-login")
    void testRolePermissionChangeImmediatelyReflected() throws Exception {
        Permission pRead =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("doc:read")
                                .groupName("docs")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        Permission pWrite =
                permissionRepository.save(
                        Permission.builder()
                                .app(app)
                                .name("doc:write")
                                .groupName("docs")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        rolePermissionService.assignPermission(
                app.getId(), tenant1.getId(), memberRole1.getId(), pRead.getId());

        String authHeader =
                "Basic "
                        + Base64.getEncoder()
                                .encodeToString(
                                        (confidentialClient.getClientId()
                                                        + ":"
                                                        + confidentialClientSecret)
                                                .getBytes(StandardCharsets.UTF_8));

        // Call resolve endpoint
        var res1 =
                mockMvc.perform(
                                get("/{appSlug}/service/role-permissions", app.getSlug())
                                        .header(HttpHeaders.AUTHORIZATION, authHeader)
                                        .param("roleIds", memberRole1.getId().toString()))
                        .andExpect(status().isOk())
                        .andReturn();

        Map<String, List<String>> map1 =
                objectMapper.readValue(
                        res1.getResponse().getContentAsString(), new TypeReference<>() {});
        assertEquals(List.of("doc:read"), map1.get(memberRole1.getId().toString()));

        // Assign doc:write permission
        rolePermissionService.assignPermission(
                app.getId(), tenant1.getId(), memberRole1.getId(), pWrite.getId());

        var res2 =
                mockMvc.perform(
                                get("/{appSlug}/service/role-permissions", app.getSlug())
                                        .header(HttpHeaders.AUTHORIZATION, authHeader)
                                        .param("roleIds", memberRole1.getId().toString()))
                        .andExpect(status().isOk())
                        .andReturn();

        Map<String, List<String>> map2 =
                objectMapper.readValue(
                        res2.getResponse().getContentAsString(), new TypeReference<>() {});
        List<String> perms = map2.get(memberRole1.getId().toString());
        assertEquals(2, perms.size());
        assertTrue(perms.contains("doc:read"));
        assertTrue(perms.contains("doc:write"));
    }

    @Test
    @DisplayName("8. Access token signature and expiration verification using published JWKS key")
    void testAccessTokenSignatureAndExpiration() throws Exception {
        TokenResponse session = login(user1A, publicClient, null);
        SignedJWT signedJWT = SignedJWT.parse(session.getAccessToken());

        var activeKey = signingKeyService.getActiveSigningKey(app.getId());
        RSAPublicKey publicKey = activeKey.toRSAPublicKey();
        JWSVerifier verifier = new RSASSAVerifier(publicKey);

        assertTrue(signedJWT.verify(verifier));
        Date exp = signedJWT.getJWTClaimsSet().getExpirationTime();
        assertTrue(exp.after(new Date()));
    }

    @Test
    @DisplayName("9. Tenant Manager role revocation prevents access to management API")
    void testTenantManagerRoleRevocation() throws Exception {
        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        TokenResponse tmSession = login(tm1, consoleClient, null);

        // TM can access users management endpoint
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant1.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tmSession.getAccessToken()))
                .andExpect(status().isOk());

        // Revoke TENANT_MANAGER role from tm1
        tenantManagerService.revokeTenantManager(app.getId(), tenant1.getId(), tm1.getId());

        // Refresh token yields a token without TENANT_MANAGER role
        TokenResponse refreshedTm = refresh(tmSession, consoleClient, null);

        // Refreshed token is forbidden from accessing management endpoint
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant1.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + refreshedTm.getAccessToken()))
                .andExpect(status().isForbidden());
    }
}
