package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class SigningKeyApiTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private AppManager primaryOwner;
    private AppManager regularMember;
    private App app;
    private IssuedAccessToken primaryOwnerToken;
    private IssuedAccessToken regularMemberToken;

    @BeforeEach
    void setUp() {
        primaryOwner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("po-" + UUID.randomUUID() + "@example.com")
                                .firstName("Primary")
                                .lastName("Owner")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        regularMember =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("member-" + UUID.randomUUID() + "@example.com")
                                .firstName("Regular")
                                .lastName("Member")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        primaryOwner.getId(),
                        "Key App",
                        "key-app-" + UUID.randomUUID().toString().substring(0, 8));

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(app)
                        .appManager(regularMember)
                        .primaryOwner(false)
                        .status(AppMembershipStatus.ACTIVE)
                        .build());

        primaryOwnerToken = accessTokenIssuer.issueForAppManager(primaryOwner);
        regularMemberToken = accessTokenIssuer.issueForAppManager(regularMember);
    }

    @Test
    @DisplayName("GET /api/v1/apps/{appId}/signing-keys returns keys without private key fields")
    void testListKeysSafe() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/" + app.getId() + "/signing-keys")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + primaryOwnerToken.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kid", not(emptyString())))
                .andExpect(jsonPath("$[0].publicKey", not(emptyString())))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].privateKey").doesNotExist())
                .andExpect(jsonPath("$[0].privateKeyEncrypted").doesNotExist());
    }

    @Test
    @DisplayName("Non-primary owner member cannot rotate signing keys (returns 403 Forbidden)")
    void testNonPrimaryOwnerCannotRotate() throws Exception {
        mockMvc.perform(
                        post("/api/v1/apps/" + app.getId() + "/signing-keys/rotate")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + regularMemberToken.tokenValue()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "Primary owner rotates key successfully; token issued prior to rotation remains valid")
    void testPrimaryOwnerRotatesKey() throws Exception {
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("tenant-" + UUID.randomUUID())
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("User")
                                .lastName("Active")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());

        // Issue token with current active key
        IssuedAccessToken userTokenBeforeRotation =
                accessTokenIssuer.issueForUser(user, app, tenant, client, List.of("ROLE_USER"));

        // Rotate key
        mockMvc.perform(
                        post("/api/v1/apps/" + app.getId() + "/signing-keys/rotate")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + primaryOwnerToken.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.kid", not(emptyString())));

        // Token issued prior to rotation must still be accepted by /api/v1/me because old key is
        // RETIRING
        mockMvc.perform(
                        get("/api/v1/me")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + userTokenBeforeRotation.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("USER"))
                .andExpect(jsonPath("$.id").value(user.getId().toString()));
    }
}
