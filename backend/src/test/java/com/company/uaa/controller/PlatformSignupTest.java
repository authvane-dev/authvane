package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.platform.PlatformSignupRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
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
class PlatformSignupTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @MockitoBean private MailService mailSender;

    @Test
    @DisplayName(
            "New email signup returns 202, creates pending manager and app, sends verification email")
    void testNewSignupSuccess() throws Exception {
        String slug = "signup-app-" + UUID.randomUUID().toString().substring(0, 8);
        String email = "signup-" + UUID.randomUUID() + "@example.com";

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email(email)
                        .password("StrongP@ssw0rd!123")
                        .firstName("John")
                        .lastName("Doe")
                        .appName("My Signup App")
                        .appSlug(slug)
                        .build();

        mockMvc.perform(
                        post("/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted());

        AppManager manager = appManagerRepository.findByEmail(email).orElseThrow();
        assertEquals(AppManagerStatus.PENDING_VERIFICATION, manager.getStatus());

        App app = appRepository.findBySlug(slug).orElseThrow();
        assertEquals(AppStatus.ACTIVE, app.getStatus());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(m -> m.to().equals(email)));
    }

    @Test
    @DisplayName(
            "Existing email signup returns 202, does not create new manager or app, sends notification email")
    void testExistingEmailSignup() throws Exception {
        String email = "existing-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Existing")
                        .lastName("Manager")
                        .passwordHash("argon2")
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        long managerCountBefore = appManagerRepository.count();
        long appCountBefore = appRepository.count();

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email(email)
                        .password("StrongP@ssw0rd!123")
                        .firstName("John")
                        .lastName("Doe")
                        .appName("Another App")
                        .appSlug("another-app-" + UUID.randomUUID().toString().substring(0, 8))
                        .build();

        mockMvc.perform(
                        post("/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted());

        assertEquals(managerCountBefore, appManagerRepository.count());
        assertEquals(appCountBefore, appRepository.count());

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(m -> m.to().equals(email)));
    }

    @Test
    @DisplayName("Signup with existing slug returns 409 Conflict")
    void testExistingSlugReturns409() throws Exception {
        String slug = "existing-slug-" + UUID.randomUUID().toString().substring(0, 8);
        appRepository.save(
                App.builder().slug(slug).name("Existing App").status(AppStatus.ACTIVE).build());

        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email("new-" + UUID.randomUUID() + "@example.com")
                        .password("StrongP@ssw0rd!123")
                        .firstName("John")
                        .lastName("Doe")
                        .appName("New App")
                        .appSlug(slug)
                        .build();

        mockMvc.perform(
                        post("/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("slug_taken"));
    }

    @Test
    @DisplayName("Signup with weak password returns 400 Bad Request")
    void testWeakPasswordReturns400() throws Exception {
        PlatformSignupRequest request =
                PlatformSignupRequest.builder()
                        .email("weak-" + UUID.randomUUID() + "@example.com")
                        .password("short")
                        .firstName("John")
                        .lastName("Doe")
                        .appName("App")
                        .appSlug("slug-" + UUID.randomUUID().toString().substring(0, 8))
                        .build();

        mockMvc.perform(
                        post("/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
