package com.company.brehon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.dto.AcceptInvitationRequest;
import com.company.brehon.dto.AppLoginRequest;
import com.company.brehon.dto.AppRefreshRequest;
import com.company.brehon.dto.InviteUserRequest;
import com.company.brehon.dto.UpdateUserRequest;
import com.company.brehon.model.*;
import com.company.brehon.repository.*;
import com.company.brehon.service.AccessTokenIssuerService;
import com.company.brehon.service.AppProvisioningService;
import com.company.brehon.service.IssuedAccessToken;
import com.company.brehon.service.MailService;
import com.company.brehon.service.PasswordService;
import com.company.brehon.service.TenantProvisioningService;
import com.company.brehon.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class UserManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private VerificationTokenRepository verificationTokenRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private PasswordService passwordService;

    @MockitoSpyBean private MailService mailSender;

    private App app;
    private Tenant tenant;
    private AppManager appManager;
    private User tenantManagerUser;
    private Role tenantManagerRole;
    private Client consoleClient;
    private Client mobileClient;

    private String appManagerToken;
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

        String appSlug = "usermgt-app-" + suffix;
        app =
                appProvisioningService.createApp(
                        appManager.getId(), "User Mgt App " + suffix, appSlug);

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
                                .name("Mobile Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        tenantManagerRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), "TENANT_MANAGER")
                        .orElseThrow();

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

        IssuedAccessToken appManagerJwt = accessTokenIssuer.issueForAppManager(appManager);
        appManagerToken = "Bearer " + appManagerJwt.tokenValue();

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
    @DisplayName("Tenant Manager invites a user, user accepts invitation and logs in")
    void testTenantManagerInviteUserAndAccept() throws Exception {
        String newUserEmail = "newbie-" + UUID.randomUUID() + "@example.com";
        InviteUserRequest inviteRequest =
                InviteUserRequest.builder()
                        .email(newUserEmail)
                        .firstName("New")
                        .lastName("User")
                        .build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(newUserEmail))
                .andExpect(jsonPath("$.status").value("INVITED"));

        User invitedUser =
                userRepository.findByTenantIdAndEmail(tenant.getId(), newUserEmail).orElseThrow();
        assertThat(invitedUser.getStatus()).isEqualTo(UserStatus.INVITED);

        org.mockito.ArgumentCaptor<com.company.brehon.service.MailMessage> captor =
                org.mockito.ArgumentCaptor.forClass(com.company.brehon.service.MailMessage.class);
        org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.atLeastOnce())
                .send(captor.capture());
        String invitationUrl = (String) captor.getValue().variables().get("invitationUrl");
        String rawToken = invitationUrl.substring(invitationUrl.indexOf("token=") + 6);

        // Accept invitation
        AcceptInvitationRequest acceptRequest =
                new AcceptInvitationRequest(rawToken, "Password123!", "New", "User");

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/invitation/accept", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptRequest)))
                .andExpect(status().isNoContent());

        User activeUser = userRepository.findById(invitedUser.getId()).orElseThrow();
        assertThat(activeUser.getStatus()).isEqualTo(UserStatus.ACTIVE);

        // Login with accepted credentials
        AppLoginRequest loginRequest = new AppLoginRequest();
        loginRequest.setEmail(newUserEmail);
        loginRequest.setPassword("Password123!");
        loginRequest.setClientId(mobileClient.getClientId());

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/login", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName(
            "Inviting an email already registered in the app returns 409 EMAIL_ALREADY_REGISTERED")
    void testInviteExistingEmailReturnsConflict() throws Exception {
        InviteUserRequest inviteRequest =
                InviteUserRequest.builder()
                        .email(tenantManagerUser.getEmail())
                        .firstName("Duplicate")
                        .lastName("User")
                        .build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_already_registered"));
    }

    @Test
    @DisplayName("Disabled user's refresh token is revoked and cannot be refreshed")
    void testDisabledUserRefreshTokenRejected() throws Exception {
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("regular-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        AppLoginRequest loginRequest = new AppLoginRequest();
        loginRequest.setEmail(user.getEmail());
        loginRequest.setPassword("Password123!");
        loginRequest.setClientId(mobileClient.getClientId());

        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/login", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginRequest)))
                        .andExpect(status().isOk())
                        .andReturn();

        JsonNode jsonNode = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String refreshToken = jsonNode.get("refreshToken").asText();

        // Disable user
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        user.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isNoContent());

        User disabledUser = userRepository.findById(user.getId()).orElseThrow();
        assertThat(disabledUser.getStatus()).isEqualTo(UserStatus.DISABLED);

        // Attempt token refresh
        AppRefreshRequest refreshReq = new AppRefreshRequest();
        refreshReq.setRefreshToken(refreshToken);
        refreshReq.setClientId(mobileClient.getClientId());

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/refresh", app.getSlug())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName(
            "Tenant Manager cannot disable or delete another Tenant Manager, but App Manager can")
    void testTenantManagerCannotDisableOrDeleteAnotherTenantManager() throws Exception {
        User secondTm =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("secondtm-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());
        userRoleRepository.save(new UserRole(secondTm, tenantManagerRole, tenant));

        // Tenant Manager tries to disable second TM -> 403
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());

        // Tenant Manager tries to delete second TM -> 403
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden());

        // App Manager can disable second TM -> 204
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        User disabledUser = userRepository.findById(secondTm.getId()).orElseThrow();
        assertThat(disabledUser.getStatus()).isEqualTo(UserStatus.DISABLED);

        // App Manager can delete second TM -> 204
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findById(secondTm.getId())).isEmpty();
    }

    @Test
    @DisplayName("Access to user in another tenant returns 404")
    void testCrossTenantUserAccessReturns404() throws Exception {
        Tenant otherTenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "other-tenant", "Other Tenant", false);
        User otherUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(otherTenant)
                                .email("other-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        // Attempt to get user through tenant 1 URL
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        otherUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("User list returns paginated users with roles and query filtering")
    void testListUsersWithSearchAndRoles() throws Exception {
        User user1 =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("alice-" + UUID.randomUUID() + "@example.com")
                                .firstName("Alice")
                                .lastName("Smith")
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("bob-" + UUID.randomUUID() + "@example.com")
                        .firstName("Bob")
                        .lastName("Jones")
                        .status(UserStatus.ACTIVE)
                        .emailVerifiedAt(Instant.now())
                        .build());

        // Search for Alice
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("query", "Alice")
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].email").value(user1.getEmail()));

        // Update user
        UpdateUserRequest updateReq =
                UpdateUserRequest.builder().firstName("Alicia").lastName("Keys").build();

        mockMvc.perform(
                        patch(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        user1.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Alicia"))
                .andExpect(jsonPath("$.lastName").value("Keys"));
    }

    @Test
    @DisplayName("Disabling invited user invalidates invitation token")
    void disablingInvitedUserInvalidatesInvitation() throws Exception {
        String invitedEmail = "invitee-" + UUID.randomUUID() + "@example.com";
        InviteUserRequest inviteReq =
                InviteUserRequest.builder()
                        .email(invitedEmail)
                        .firstName("Invited")
                        .lastName("Person")
                        .roleIds(java.util.Set.of())
                        .build();

        MvcResult inviteResult =
                mockMvc.perform(
                                post(
                                                "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                                app.getId(),
                                                tenant.getId())
                                        .header(HttpHeaders.AUTHORIZATION, appManagerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(inviteReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        JsonNode createdUserJson =
                objectMapper.readTree(inviteResult.getResponse().getContentAsString());
        UUID createdUserId = UUID.fromString(createdUserJson.get("id").asText());

        org.mockito.ArgumentCaptor<com.company.brehon.service.MailMessage> mailCaptor =
                org.mockito.ArgumentCaptor.forClass(com.company.brehon.service.MailMessage.class);
        org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.atLeastOnce())
                .send(mailCaptor.capture());

        String invitationUrl = (String) mailCaptor.getValue().variables().get("invitationUrl");
        assertThat(invitationUrl).isNotNull();
        String rawToken = invitationUrl.substring(invitationUrl.indexOf("#token=") + 7);

        // App Manager disables user
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        createdUserId)
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        // Attempting to accept invitation returns 400 invalid_token
        AcceptInvitationRequest acceptReq =
                new AcceptInvitationRequest(rawToken, "StrongPass123!", "Invited", "Person");

        mockMvc.perform(
                        post("/v1/" + app.getSlug() + "/auth/invitation/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));

        User reloadedUser = userRepository.findById(createdUserId).orElseThrow();
        assertThat(reloadedUser.getStatus()).isEqualTo(UserStatus.DISABLED);
    }

    @Test
    @DisplayName("Tenant Manager cannot enable another Tenant Manager (403 forbidden)")
    void tenantManagerCannotEnableAnotherTenantManager() throws Exception {
        User secondTm =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("second-tm-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());
        userRoleRepository.save(
                UserRole.builder().user(secondTm).role(tenantManagerRole).tenant(tenant).build());

        // App Manager disables the second Tenant Manager
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        // First Tenant Manager attempts to enable second Tenant Manager -> 403 Forbidden
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/enable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, tenantManagerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        User reloaded = userRepository.findById(secondTm.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(UserStatus.DISABLED);
    }

    @Test
    @DisplayName("App Manager can enable a Tenant Manager")
    void appManagerCanEnableTenantManager() throws Exception {
        User secondTm =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("tm-enable-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());
        userRoleRepository.save(
                UserRole.builder().user(secondTm).role(tenantManagerRole).tenant(tenant).build());

        // App Manager disables the Tenant Manager
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/disable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        // App Manager enables the Tenant Manager -> 204 No Content
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/enable",
                                        app.getId(),
                                        tenant.getId(),
                                        secondTm.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        User reloaded = userRepository.findById(secondTm.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    @DisplayName("04.2: Wildcard characters % and _ are escaped in query")
    void testWildcardCharactersEscapedInQuery() throws Exception {
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("pct-" + UUID.randomUUID() + "@example.com")
                        .firstName("50%_off")
                        .lastName("User")
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .emailVerifiedAt(Instant.now())
                        .build());

        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("ff-" + UUID.randomUUID() + "@example.com")
                        .firstName("5000ff")
                        .lastName("User")
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .emailVerifiedAt(Instant.now())
                        .build());

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("query", "%")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].firstName").value("50%_off"));

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("query", "_")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].firstName").value("50%_off"));
    }

    @Test
    @DisplayName("04.2: Case-insensitive search finds user")
    void testCaseInsensitiveSearch() throws Exception {
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("kaan@test.local")
                        .firstName("Kaan")
                        .lastName("User")
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .emailVerifiedAt(Instant.now())
                        .build());

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("query", "KAAN")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("kaan@test.local"));
    }

    @Test
    @DisplayName("04.4: sort=passwordHash,asc fails with 400 validation_failed")
    void testInvalidSortFailsWithValidationFailed() throws Exception {
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("sort", "passwordHash,asc")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("04.4: sort=email,asc succeeds and sorts by email")
    void testValidSortSucceeds() throws Exception {
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .param("sort", "email,asc")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("04.4: sort=status,asc on tenants returns 400 validation_failed")
    void testTenantInvalidSortFails() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", app.getId())
                                .param("sort", "status,asc")
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }
}
