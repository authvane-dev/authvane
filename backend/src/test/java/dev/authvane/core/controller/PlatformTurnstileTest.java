package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.PasswordResetRequest;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.dto.PlatformSignupRequest;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.TurnstileVerifier;
import dev.authvane.core.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformTurnstileTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;

    @MockitoBean private TurnstileVerifier turnstileVerifier;

    @BeforeEach
    void setUp() {
        authvaneProperties.getTurnstile().setSecretKey("inst-secret");
        authvaneProperties.getTurnstile().setFailOpen(false);
        reset(turnstileVerifier);
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getTurnstile().setSecretKey("");
        authvaneProperties.getTurnstile().setFailOpen(false);
    }

    @Test
    @DisplayName(
            "Platform login rejects missing/failed/wrong-action token without incrementing lockout, and passes valid token")
    void platformLoginTurnstile() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("ts-login-" + UUID.randomUUID() + "@example.com")
                                .firstName("Turn")
                                .lastName("Stile")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // Missing token -> 400 turnstile_failed, no lockout increment
        PlatformLoginRequest missing =
                PlatformLoginRequest.builder()
                        .email(manager.getEmail())
                        .password("WrongPass!")
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(missing)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));
        assertEquals(
                0,
                appManagerRepository.findById(manager.getId()).orElseThrow().getFailedLoginCount());

        // Wrong action ("signup" on login) -> 400 turnstile_failed
        when(turnstileVerifier.verify(eq("inst-secret"), eq("tok-signup"), any()))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, "signup", List.of()));
        PlatformLoginRequest wrongAction =
                PlatformLoginRequest.builder()
                        .email(manager.getEmail())
                        .password("ManagerPass123!")
                        .turnstileToken("tok-signup")
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongAction)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        // Valid token with matching action -> 200 OK
        when(turnstileVerifier.verify(eq("inst-secret"), eq("tok-login"), any()))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, "login", List.of()));
        PlatformLoginRequest valid =
                PlatformLoginRequest.builder()
                        .email(manager.getEmail())
                        .password("ManagerPass123!")
                        .turnstileToken("tok-login")
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Platform signup and forgot-password enforce Turnstile before any write or email")
    void platformSignupAndForgotPasswordTurnstile() throws Exception {
        long outboxBefore = mailOutboxRepository.count();

        PlatformSignupRequest signup =
                PlatformSignupRequest.builder()
                        .email("ts-signup-" + UUID.randomUUID() + "@example.com")
                        .password("ManagerPass123!")
                        .firstName("Turn")
                        .lastName("Stile")
                        .appName("TS App")
                        .appSlug("ts-app-" + UUID.randomUUID().toString().substring(0, 8))
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(signup)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        PasswordResetRequest forgot =
                PasswordResetRequest.builder()
                        .email("ts-forgot-" + UUID.randomUUID() + "@example.com")
                        .build();
        mockMvc.perform(
                        post("/v1/platform/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(forgot)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("turnstile_failed"));

        assertEquals(outboxBefore, mailOutboxRepository.count());
    }
}
