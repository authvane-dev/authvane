package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.dto.PasswordGrantRequest;
import com.authvane.core.dto.PasswordResetConfirmRequest;
import com.authvane.core.dto.PlatformLoginRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.model.VerificationTokenType;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.service.VerificationOwner;
import com.authvane.core.service.VerificationTokenService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PasswordResetUnlockTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private VerificationTokenService verificationTokenService;
    @Autowired private PasswordService passwordService;

    @Test
    @DisplayName(
            "Platform password reset clears lock and records ACCOUNT_UNLOCKED only when locked")
    void platformPasswordResetUnlocks() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("reset-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Reset")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("OldPassword123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .lockedUntil(Instant.now().plus(Duration.ofMinutes(15)))
                                .lockoutCount(2)
                                .failedLoginCount(3)
                                .build());

        String token =
                verificationTokenService.issue(
                        VerificationTokenType.PASSWORD_RESET,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        PasswordResetConfirmRequest req =
                PasswordResetConfirmRequest.builder()
                        .token(token)
                        .newPassword("NewPassword123!")
                        .build();

        mockMvc.perform(
                        post("/v1/platform/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNoContent());

        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertNull(reloaded.getLockedUntil());
        assertEquals(0, reloaded.getLockoutCount());
        assertEquals(0, reloaded.getFailedLoginCount());

        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.ACCOUNT_UNLOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && manager.getId().equals(e.getTargetId())
                                                && "PASSWORD_RESET"
                                                        .equals(e.getDetails().get("reason"))));

        // Manager can sign in immediately with new password
        PlatformLoginRequest loginReq =
                PlatformLoginRequest.builder()
                        .email(manager.getEmail())
                        .password("NewPassword123!")
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("App user password reset clears lock and records ACCOUNT_UNLOCKED")
    void appPasswordResetUnlocks() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "reset-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(manager.getId(), "Reset App", slug);
        Tenant tenant =
                tenantProvisioningService.createTenant(app.getId(), "default", "Default", false);
        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("pub-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("reset-user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("OldUserPass123!"))
                                .status(UserStatus.ACTIVE)
                                .lockedUntil(Instant.now().plus(Duration.ofMinutes(15)))
                                .lockoutCount(1)
                                .build());

        String token =
                verificationTokenService.issue(
                        VerificationTokenType.PASSWORD_RESET,
                        new VerificationOwner.UserOwner(user.getId()));

        PasswordResetConfirmRequest req =
                PasswordResetConfirmRequest.builder()
                        .token(token)
                        .newPassword("NewUserPass123!")
                        .build();

        mockMvc.perform(
                        post("/v1/{appSlug}/auth/password/reset", slug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNoContent());

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertNull(reloaded.getLockedUntil());
        assertEquals(0, reloaded.getLockoutCount());

        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.ACCOUNT_UNLOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && user.getId().equals(e.getTargetId())
                                                && "PASSWORD_RESET"
                                                        .equals(e.getDetails().get("reason"))));

        // User can sign in immediately
        PasswordGrantRequest loginReq =
                new PasswordGrantRequest(client.getClientId(), user.getEmail(), "NewUserPass123!");
        mockMvc.perform(
                        post("/v1/{appSlug}/auth/token", slug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk());
    }
}
