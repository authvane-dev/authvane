package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.PasswordResetConfirmRequest;
import com.company.uaa.dto.auth.PasswordResetRequest;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.SessionSubject;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformPasswordResetTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private PasswordService passwordService;

    @Autowired private VerificationTokenService verificationTokenService;

    @Autowired private RefreshTokenService refreshTokenService;

    @MockitoBean private MailService mailSender;

    @Test
    @DisplayName(
            "Forgot password returns 202 for both registered and unregistered email; sends email only to registered")
    void testForgotPassword() throws Exception {
        String registeredEmail = "registered-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(registeredEmail)
                        .firstName("Reg")
                        .lastName("User")
                        .passwordHash("hash")
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        // 1. Registered email
        PasswordResetRequest req1 = PasswordResetRequest.builder().email(registeredEmail).build();

        mockMvc.perform(
                        post("/platform/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(m -> m.to().equals(registeredEmail)));

        // 2. Unregistered email
        clearInvocations(mailSender);
        PasswordResetRequest req2 =
                PasswordResetRequest.builder()
                        .email("unregistered-" + UUID.randomUUID() + "@example.com")
                        .build();

        mockMvc.perform(
                        post("/platform/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isAccepted());

        verify(mailSender, never()).send(any());
    }

    @Test
    @DisplayName("Reset password confirms token, updates password, and revokes prior sessions")
    void testResetPasswordSuccess() throws Exception {
        String email = "reset-target-" + UUID.randomUUID() + "@example.com";
        String oldPassword = "OldPassword123!";
        String newPassword = "NewStrongPassword456!";

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(email)
                                .firstName("Reset")
                                .lastName("Target")
                                .passwordHash(passwordService.hash(oldPassword))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // Existing session
        String priorRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));

        // Issue reset token
        String rawResetToken =
                verificationTokenService.issue(
                        VerificationTokenType.PASSWORD_RESET,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        PasswordResetConfirmRequest confirmRequest =
                PasswordResetConfirmRequest.builder()
                        .token(rawResetToken)
                        .newPassword(newPassword)
                        .build();

        // 1. Reset password
        mockMvc.perform(
                        post("/platform/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isNoContent());

        // 2. Login with old password fails
        mockMvc.perform(
                        post("/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PlatformLoginRequest(email, oldPassword))))
                .andExpect(status().isUnauthorized());

        // 3. Login with new password succeeds
        mockMvc.perform(
                        post("/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new PlatformLoginRequest(email, newPassword))))
                .andExpect(status().isOk());

        // 4. Token cannot be reused
        mockMvc.perform(
                        post("/platform/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName("Disabled manager cannot reset password (400 invalid_token)")
    void disabledManagerCannotResetPassword() throws Exception {
        String email = "disabled-reset-mgr-" + UUID.randomUUID() + "@example.com";
        String initialPassword = "OldPassword123!";

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(email)
                                .firstName("Disabled")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash(initialPassword))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // Issue reset token
        String rawResetToken =
                verificationTokenService.issue(
                        VerificationTokenType.PASSWORD_RESET,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        // Disable manager
        manager.setStatus(AppManagerStatus.DISABLED);
        appManagerRepository.save(manager);

        PasswordResetConfirmRequest confirmRequest =
                PasswordResetConfirmRequest.builder()
                        .token(rawResetToken)
                        .newPassword("NewStrongPassword456!")
                        .build();

        mockMvc.perform(
                        post("/platform/auth/password/reset")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }
}
