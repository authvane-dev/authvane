package com.company.uaa.controller.management;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.tenant.InviteTenantManagerRequest;
import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class TenantManagerManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired
    private com.company.uaa.service.tenant.TenantProvisioningService tenantProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private VerificationTokenRepository verificationTokenRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private com.company.uaa.service.PasswordService passwordService;

    @MockitoSpyBean private MailService mailSender;

    private App app;
    private Tenant tenant1;
    private Tenant tenant2;
    private AppManager owner;
    private String appManagerToken;
    private Client consoleClient;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + suffix + "@manage.com")
                                .passwordHash("$argon2id$v=19$m=65536,t=3,p=1$fakehash")
                                .firstName("App")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(), "Manage App " + suffix, "manage-app-" + suffix);

        IssuedAccessToken mgrToken = accessTokenIssuer.issueForAppManager(owner);
        appManagerToken = "Bearer " + mgrToken.tokenValue();

        consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        tenant1 =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);

        tenant2 =
                tenantProvisioningService.createTenant(
                        app.getId(), "tenant-two-" + suffix, "Second Tenant", false);
    }

    @Test
    @DisplayName(
            "14.2.1: Invite new user as Tenant Manager, accept invitation, and access tenant via console")
    void testInviteNewUserAndAccept() throws Exception {
        String newEmail = "new-tm-" + UUID.randomUUID().toString().substring(0, 6) + "@test.com";

        InviteTenantManagerRequest inviteRequest =
                InviteTenantManagerRequest.builder()
                        .email(newEmail)
                        .firstName("Alice")
                        .lastName("Manager")
                        .build();

        // 1. App Manager invites new TM
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(newEmail))
                .andExpect(jsonPath("$.status").value("INVITED"));

        verify(mailSender, atLeastOnce()).send(any());

        User invitedUser = userRepository.findByAppIdAndEmail(app.getId(), newEmail).orElseThrow();
        assertThat(invitedUser.getStatus()).isEqualTo(UserStatus.INVITED);

        // Verify verification token was issued
        VerificationToken vToken =
                verificationTokenRepository.findAll().stream()
                        .filter(
                                t ->
                                        t.getTokenType() == VerificationTokenType.INVITATION
                                                && t.getUser() != null
                                                && t.getUser().getId().equals(invitedUser.getId()))
                        .findFirst()
                        .orElseThrow();
        assertThat(vToken).isNotNull();

        // Activate user and set password
        invitedUser.setStatus(UserStatus.ACTIVE);
        invitedUser.setEmailVerifiedAt(java.time.Instant.now());
        invitedUser.setPasswordHash(passwordService.hash("Password123!"));
        userRepository.save(invitedUser);

        // Login with console client
        AppLoginRequest loginRequest =
                AppLoginRequest.builder()
                        .email(newEmail)
                        .password("Password123!")
                        .clientId(consoleClient.getClientId())
                        .build();

        MvcResult loginResult =
                mockMvc.perform(
                                post("/{appSlug}/auth/login", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginRequest)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andReturn();

        String accessToken =
                objectMapper
                        .readTree(loginResult.getResponse().getContentAsString())
                        .get("accessToken")
                        .asText();

        // Tenant Manager accesses tenant details
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenant1.getId().toString()));
    }

    @Test
    @DisplayName("14.2.2: Assign existing user in same tenant as Tenant Manager")
    void testAssignExistingUserInSameTenant() throws Exception {
        String existingEmail =
                "existing-" + UUID.randomUUID().toString().substring(0, 6) + "@test.com";

        User existingUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email(existingEmail)
                                .firstName("Bob")
                                .lastName("Existing")
                                .status(UserStatus.ACTIVE)
                                .build());

        InviteTenantManagerRequest request =
                InviteTenantManagerRequest.builder()
                        .email(existingEmail)
                        .firstName("Bob")
                        .lastName("Updated")
                        .build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(existingEmail))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(mailSender, atLeastOnce()).send(any());

        // Verify user now has TENANT_MANAGER role
        boolean hasRole =
                userRoleRepository
                        .findByUserIdAndTenantIdAndRoleName(
                                existingUser.getId(), tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .isPresent();
        assertThat(hasRole).isTrue();

        // Verify audit event recorded
        boolean auditExists =
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.TENANT_MANAGER_ASSIGNED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && existingUser.getId().equals(e.getTargetId()));
        assertThat(auditExists).isTrue();

        // Duplicate assignment returns 409
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName(
            "14.2.3: Assigning user belonging to another tenant returns 409 EMAIL_IN_OTHER_TENANT")
    void testEmailBelongingToAnotherTenantReturns409() throws Exception {
        String otherEmail =
                "other-tenant-" + UUID.randomUUID().toString().substring(0, 6) + "@test.com";

        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant2)
                        .email(otherEmail)
                        .status(UserStatus.ACTIVE)
                        .build());

        InviteTenantManagerRequest request =
                InviteTenantManagerRequest.builder()
                        .email(otherEmail)
                        .firstName("Other")
                        .lastName("Tenant")
                        .build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_in_other_tenant"));
    }

    @Test
    @DisplayName("14.2.4: Tenant Manager cannot assign another Tenant Manager (403)")
    void testTenantManagerCannotAssignAnotherTenantManager() throws Exception {
        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        User tmUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email(
                                        "tm-caller@"
                                                + UUID.randomUUID().toString().substring(0, 6)
                                                + ".com")
                                .status(UserStatus.ACTIVE)
                                .build());
        userRoleRepository.save(new UserRole(tmUser, tmRole, tenant1));

        IssuedAccessToken tmToken =
                accessTokenIssuer.issueForUser(
                        tmUser, app, tenant1, consoleClient, List.of(BuiltInRoles.TENANT_MANAGER));

        InviteTenantManagerRequest request =
                InviteTenantManagerRequest.builder().email("someone-else@test.com").build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        app.getId(),
                                        tenant1.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken.tokenValue())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "14.2.5: Revoking Tenant Manager role immediately denies console access but retains user")
    void testRevokeTenantManagerRole() throws Exception {
        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        User tmUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email(
                                        "revoked-tm@"
                                                + UUID.randomUUID().toString().substring(0, 6)
                                                + ".com")
                                .status(UserStatus.ACTIVE)
                                .build());
        userRoleRepository.save(new UserRole(tmUser, tmRole, tenant1));

        IssuedAccessToken tmToken =
                accessTokenIssuer.issueForUser(
                        tmUser, app, tenant1, consoleClient, List.of(BuiltInRoles.TENANT_MANAGER));

        // Access works before revocation
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tmToken.tokenValue()))
                .andExpect(status().isOk());

        // Revoke via App Manager
        mockMvc.perform(
                        delete(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers/{userId}",
                                        app.getId(),
                                        tenant1.getId(),
                                        tmUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, appManagerToken))
                .andExpect(status().isNoContent());

        // Access immediately denied
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants/{tenantId}", app.getId(), tenant1.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tmToken.tokenValue()))
                .andExpect(status().isForbidden());

        // User is still present in database
        assertThat(userRepository.findById(tmUser.getId())).isPresent();

        // Audit event recorded
        boolean revokedAuditExists =
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.TENANT_MANAGER_REVOKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && tmUser.getId().equals(e.getTargetId()));
        assertThat(revokedAuditExists).isTrue();
    }
}
