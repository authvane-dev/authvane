package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.dto.PlatformSignupRequest;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.TurnstileVerifier;
import dev.authvane.core.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "authvane.platform.signup=closed")
class PlatformSignupClosedTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;

    @MockitoBean private TurnstileVerifier turnstileVerifier;

    @AfterEach
    void tearDown() {
        authvaneProperties.getTurnstile().setSecretKey("");
        reset(turnstileVerifier);
    }

    @Test
    @DisplayName(
            "Closed signup returns 403 platform_signup_disabled without creating records or queueing email")
    void signupRejectedWhenClosed() throws Exception {
        long managersBefore = appManagerRepository.count();
        long appsBefore = appRepository.count();
        long outboxBefore = mailOutboxRepository.count();

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email("closed-" + UUID.randomUUID() + "@example.com")
                        .password("StrongP@ssw0rd!123")
                        .firstName("Jane")
                        .lastName("Doe")
                        .appName("Closed App")
                        .appSlug("closed-app-" + UUID.randomUUID().toString().substring(0, 8))
                        .build();

        mockMvc.perform(
                        post("/v1/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("platform_signup_disabled"));

        assertEquals(managersBefore, appManagerRepository.count());
        assertEquals(appsBefore, appRepository.count());
        assertEquals(outboxBefore, mailOutboxRepository.count());
    }

    @Test
    @DisplayName("Closed signup with an existing slug returns 403 instead of 409")
    void existingSlugStillReturns403WhenClosed() throws Exception {
        String slug = "taken-closed-" + UUID.randomUUID().toString().substring(0, 8);
        appRepository.save(
                App.builder().slug(slug).name("Existing App").status(AppStatus.ACTIVE).build());

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email("closed-slug-" + UUID.randomUUID() + "@example.com")
                        .password("StrongP@ssw0rd!123")
                        .firstName("Jane")
                        .lastName("Doe")
                        .appName("Another App")
                        .appSlug(slug)
                        .build();

        mockMvc.perform(
                        post("/v1/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("platform_signup_disabled"));
    }

    @Test
    @DisplayName("Existing App Manager can still log in when signup is closed")
    void existingManagerCanLoginWhenClosed() throws Exception {
        String email = "active-closed-" + UUID.randomUUID() + "@example.com";
        String password = "StrongP@ssw0rd!123";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Active")
                        .lastName("Manager")
                        .passwordHash(passwordService.hash(password))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        PlatformLoginRequest loginRequest =
                PlatformLoginRequest.builder().email(email).password(password).build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    @DisplayName("Closed signup rejects before Turnstile verification when Turnstile is enabled")
    void closedSignupSkipsTurnstileVerification() throws Exception {
        authvaneProperties.getTurnstile().setSecretKey("test-turnstile-secret");

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email("closed-turnstile-" + UUID.randomUUID() + "@example.com")
                        .password("StrongP@ssw0rd!123")
                        .firstName("Jane")
                        .lastName("Doe")
                        .appName("Turnstile App")
                        .appSlug("turnstile-app-" + UUID.randomUUID().toString().substring(0, 8))
                        .build();

        mockMvc.perform(
                        post("/v1/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("platform_signup_disabled"));

        verifyNoInteractions(turnstileVerifier);
    }
}
