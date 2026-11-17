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
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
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
class SessionIsolationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private PasswordService passwordService;

    private App appA;
    private Tenant tenantA1;
    private Tenant tenantA2;
    private Client clientA;

    private App appB;
    private Tenant tenantB1;
    private Client clientB;

    private String sharedEmail;
    private String passwordA = "PasswordAppA123!";
    private String passwordB = "PasswordAppB456!";
    private User userA1;
    private User userB;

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

        // App A with two tenants A1 and A2
        String slugA = "iso-a-" + UUID.randomUUID().toString().substring(0, 8);
        appA = appProvisioningService.createApp(manager.getId(), "Isolation App A", slugA);
        tenantA1 =
                tenantProvisioningService.createTenant(
                        appA.getId(), "tenant-a1", "Tenant A1", false);
        tenantA2 =
                tenantProvisioningService.createTenant(
                        appA.getId(), "tenant-a2", "Tenant A2", false);

        clientA =
                clientRepository.save(
                        Client.builder()
                                .app(appA)
                                .clientId(
                                        "pub-client-a-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client A")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        // App B with tenant B1
        String slugB = "iso-b-" + UUID.randomUUID().toString().substring(0, 8);
        appB = appProvisioningService.createApp(manager.getId(), "Isolation App B", slugB);
        tenantB1 =
                tenantProvisioningService.createTenant(
                        appB.getId(), "tenant-b1", "Tenant B1", false);

        clientB =
                clientRepository.save(
                        Client.builder()
                                .app(appB)
                                .clientId(
                                        "pub-client-b-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client B")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        sharedEmail = "shared-" + UUID.randomUUID() + "@example.com";

        // User in A1
        userA1 =
                userRepository.save(
                        User.builder()
                                .app(appA)
                                .tenant(tenantA1)
                                .email(sharedEmail)
                                .firstName("UserA")
                                .lastName("One")
                                .passwordHash(passwordService.hash(passwordA))
                                .status(UserStatus.ACTIVE)
                                .build());

        Role roleA1 =
                roleRepository.save(
                        Role.builder()
                                .app(appA)
                                .tenant(tenantA1)
                                .name("TENANT_A1_OPERATOR")
                                .builtIn(false)
                                .build());
        userRoleRepository.save(new UserRole(userA1, roleA1, tenantA1));

        // User in B1
        userB =
                userRepository.save(
                        User.builder()
                                .app(appB)
                                .tenant(tenantB1)
                                .email(sharedEmail)
                                .firstName("UserB")
                                .lastName("One")
                                .passwordHash(passwordService.hash(passwordB))
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Verify comprehensive session and cryptographic isolation across apps and tenants")
    void testSessionIsolationScenarios() throws Exception {
        // 1. Password of account in A is invalid in App B
        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(clientB.getClientId())
                                                        .email(sharedEmail)
                                                        .password(passwordA)
                                                        .build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // Login to App A
        MvcResult resA =
                mockMvc.perform(
                                post("/" + appA.getSlug() + "/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        AppLoginRequest.builder()
                                                                .clientId(clientA.getClientId())
                                                                .email(sharedEmail)
                                                                .password(passwordA)
                                                                .build())))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse tokensA =
                objectMapper.readValue(
                        resA.getResponse().getContentAsString(), TokenResponse.class);

        // Login to App B
        MvcResult resB =
                mockMvc.perform(
                                post("/" + appB.getSlug() + "/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        AppLoginRequest.builder()
                                                                .clientId(clientB.getClientId())
                                                                .email(sharedEmail)
                                                                .password(passwordB)
                                                                .build())))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse tokensB =
                objectMapper.readValue(
                        resB.getResponse().getContentAsString(), TokenResponse.class);

        // 2. Access token issued in A cannot be cryptographically verified using App B's JWKS key
        SignedJWT jwtA = SignedJWT.parse(tokensA.getAccessToken());
        RSAKey rsaKeyB = signingKeyService.getActiveSigningKey(appB.getId());
        RSASSAVerifier verifierB = new RSASSAVerifier(rsaKeyB.toRSAPublicKey());
        assertFalse(
                jwtA.verify(verifierB),
                "App A token must NOT be verifiable with App B's public key");

        // 3. Refresh token issued in A cannot be used in B
        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppRefreshRequest.builder()
                                                        .clientId(clientB.getClientId())
                                                        .refreshToken(tokensA.getRefreshToken())
                                                        .build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // 4. A1 user token claims: tenant_id is A1 and roles only contain A1's role
        assertEquals(
                tenantA1.getId().toString(), jwtA.getJWTClaimsSet().getStringClaim("tenant_id"));
        List<String> rolesA1 = jwtA.getJWTClaimsSet().getStringListClaim("roles");
        assertNotNull(rolesA1);
        assertEquals(List.of("TENANT_A1_OPERATOR"), rolesA1);

        // 5. Logging out in B does not affect session in A
        mockMvc.perform(
                        post("/" + appB.getSlug() + "/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppRefreshRequest.builder()
                                                        .clientId(clientB.getClientId())
                                                        .refreshToken(tokensB.getRefreshToken())
                                                        .build())))
                .andExpect(status().isNoContent());

        // Refresh in A still succeeds!
        mockMvc.perform(
                        post("/" + appA.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppRefreshRequest.builder()
                                                        .clientId(clientA.getClientId())
                                                        .refreshToken(tokensA.getRefreshToken())
                                                        .build())))
                .andExpect(status().isOk());
    }
}
