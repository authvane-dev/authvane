package com.company.uaa.controller.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AppForgotPasswordRequest;
import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRefreshRequest;
import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.model.enums.UserStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.repository.TenantRepository;
import com.company.uaa.repository.UserRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.tenant.TenantProvisioningService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class AppPasswordResetTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private PasswordService passwordService;

    @MockitoBean private MailService mailSender;

    private App app1;
    private App app2;
    private Tenant tenant1;
    private Tenant tenant2;
    private Client client1;
    private Client client2;

    @BeforeEach
    void setUp() {
        clearInvocations(mailSender);

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // App 1
        String slug1 = "pw-app1-" + UUID.randomUUID().toString().substring(0, 8);
        app1 = appProvisioningService.createApp(manager.getId(), "Password App 1", slug1);
        tenant1 =
                tenantProvisioningService.createTenant(
                        app1.getId(), "default", "Default Tenant", false);

        client1 =
                clientRepository.save(
                        Client.builder()
                                .app(app1)
                                .clientId(
                                        "pub-client1-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client 1")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        // App 2
        String slug2 = "pw-app2-" + UUID.randomUUID().toString().substring(0, 8);
        app2 = appProvisioningService.createApp(manager.getId(), "Password App 2", slug2);
        tenant2 =
                tenantProvisioningService.createTenant(
                        app2.getId(), "default", "Default Tenant", false);

        client2 =
                clientRepository.save(
                        Client.builder()
                                .app(app2)
                                .clientId(
                                        "pub-client2-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client 2")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Forgot password returns 202 for registered and unregistered emails")
    void testForgotPasswordRegisteredAndUnregistered() throws Exception {
        String email = "registered-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app1)
                        .tenant(tenant1)
                        .email(email)
                        .passwordHash(passwordService.hash("OldPassword123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        // 1. Registered email
        AppForgotPasswordRequest req1 =
                AppForgotPasswordRequest.builder()
                        .clientId(client1.getClientId())
                        .email(email)
                        .build();

        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(m -> m.to().equals(email)));

        // 2. Unregistered email
        clearInvocations(mailSender);
        AppForgotPasswordRequest req2 =
                AppForgotPasswordRequest.builder()
                        .clientId(client1.getClientId())
                        .email("unregistered-" + UUID.randomUUID() + "@example.com")
                        .build();

        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isAccepted());

        verify(mailSender, never()).send(any());
    }

    @Test
    @DisplayName(
            "Password reset email link routes to custom emailLinkBaseUrl when configured, otherwise console")
    void testEmailLinkRouting() throws Exception {
        String email1 = "user-console-" + UUID.randomUUID() + "@example.com";
        userRepository.save(
                User.builder()
                        .app(app1)
                        .tenant(tenant1)
                        .email(email1)
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        // Without emailLinkBaseUrl -> points to console
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppForgotPasswordRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .email(email1)
                                                        .build())))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor1 = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor1.capture());
        String actionUrl1 = (String) captor1.getValue().variables().get("actionUrl");
        assertTrue(actionUrl1.contains("/" + app1.getSlug() + "/reset-password#token="));

        // Now update app1 with emailLinkBaseUrl
        clearInvocations(mailSender);
        app1.setEmailLinkBaseUrl("https://myapp.customer.com/auth");
        appRepository.save(app1);

        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppForgotPasswordRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .email(email1)
                                                        .build())))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor2 = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor2.capture());
        String actionUrl2 = (String) captor2.getValue().variables().get("actionUrl");
        assertTrue(actionUrl2.startsWith("https://myapp.customer.com/auth/reset-password#token="));
    }

    @Test
    @DisplayName(
            "Resetting password in App 1 does not affect same email account in App 2 and revokes App 1 prior sessions")
    void testPasswordResetIsolationAndSessionRevocation() throws Exception {
        String sharedEmail = "multi-app-" + UUID.randomUUID() + "@example.com";
        String initialPassword = "InitialPassword123!";
        String newPassword = "NewStrongPassword456!";

        // User in App 1
        User user1 =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(tenant1)
                                .email(sharedEmail)
                                .passwordHash(passwordService.hash(initialPassword))
                                .status(UserStatus.ACTIVE)
                                .build());

        // User in App 2
        User user2 =
                userRepository.save(
                        User.builder()
                                .app(app2)
                                .tenant(tenant2)
                                .email(sharedEmail)
                                .passwordHash(passwordService.hash(initialPassword))
                                .status(UserStatus.ACTIVE)
                                .build());

        // Log in user 1 and user 2 to get sessions
        MvcResult res1 =
                mockMvc.perform(
                                post("/" + app1.getSlug() + "/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        AppLoginRequest.builder()
                                                                .clientId(client1.getClientId())
                                                                .email(sharedEmail)
                                                                .password(initialPassword)
                                                                .build())))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse tokens1 =
                objectMapper.readValue(
                        res1.getResponse().getContentAsString(), TokenResponse.class);

        MvcResult res2 =
                mockMvc.perform(
                                post("/" + app2.getSlug() + "/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        AppLoginRequest.builder()
                                                                .clientId(client2.getClientId())
                                                                .email(sharedEmail)
                                                                .password(initialPassword)
                                                                .build())))
                        .andExpect(status().isOk())
                        .andReturn();
        TokenResponse tokens2 =
                objectMapper.readValue(
                        res2.getResponse().getContentAsString(), TokenResponse.class);

        // Forgot password in App 1
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppForgotPasswordRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .email(sharedEmail)
                                                        .build())))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender).send(captor.capture());
        String actionUrl = (String) captor.getValue().variables().get("actionUrl");
        String rawToken = actionUrl.substring(actionUrl.indexOf("#token=") + 7);

        // Reset password in App 1
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                PasswordResetConfirmRequest.builder()
                                                        .token(rawToken)
                                                        .newPassword(newPassword)
                                                        .build())))
                .andExpect(status().isNoContent());

        // App 1: Old session is revoked
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppRefreshRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .refreshToken(tokens1.getRefreshToken())
                                                        .build())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // App 1: New password works
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .email(sharedEmail)
                                                        .password(newPassword)
                                                        .build())))
                .andExpect(status().isOk());

        // App 2: Account unaffected! Initial password still works and old session is still valid!
        mockMvc.perform(
                        post("/" + app2.getSlug() + "/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppRefreshRequest.builder()
                                                        .clientId(client2.getClientId())
                                                        .refreshToken(tokens2.getRefreshToken())
                                                        .build())))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/" + app2.getSlug() + "/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppLoginRequest.builder()
                                                        .clientId(client2.getClientId())
                                                        .email(sharedEmail)
                                                        .password(initialPassword)
                                                        .build())))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Password reset rejects 11-character password with 400 validation_failed")
    void resetRejectsElevenCharacterPassword() throws Exception {
        PasswordResetConfirmRequest req =
                PasswordResetConfirmRequest.builder()
                        .token("dummy-token")
                        .newPassword("ShortPass1!") // 11 characters
                        .build();

        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("Disabled user cannot reset password (400 invalid_token)")
    void disabledUserCannotResetPassword() throws Exception {
        String email = "disabled-reset-" + UUID.randomUUID() + "@example.com";
        User user =
                userRepository.save(
                        User.builder()
                                .app(app1)
                                .tenant(tenant1)
                                .email(email)
                                .passwordHash(passwordService.hash("OldPassword123!"))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(java.time.Instant.now())
                                .build());

        // Request password reset while ACTIVE
        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                AppForgotPasswordRequest.builder()
                                                        .clientId(client1.getClientId())
                                                        .email(email)
                                                        .build())))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        String resetUrl = (String) captor.getValue().variables().get("actionUrl");
        assertNotNull(resetUrl);
        String token = resetUrl.substring(resetUrl.indexOf("#token=") + 7);

        // Disable user
        user.setStatus(UserStatus.DISABLED);
        userRepository.save(user);

        // Attempting to reset password returns 400 invalid_token
        PasswordResetConfirmRequest confirmRequest =
                PasswordResetConfirmRequest.builder()
                        .token(token)
                        .newPassword("NewStrongPassword123!")
                        .build();

        mockMvc.perform(
                        post("/" + app1.getSlug() + "/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }
}
