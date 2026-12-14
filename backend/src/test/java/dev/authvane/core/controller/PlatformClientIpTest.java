package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.AuditEvent;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AuditEventRepository;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.support.IntegrationTest;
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
class PlatformClientIpTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private PasswordService passwordService;

    @Autowired private AuditEventRepository auditEventRepository;

    @Test
    @DisplayName("Spoofed leftmost Forwarded-For is ignored, trusted proxy rightmost is resolved")
    void spoofedLeftMostForwardedForIsIgnored() throws Exception {
        String email = "spoof-ip-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Spoof")
                        .lastName("Test")
                        .passwordHash(passwordService.hash("CorrectPassword123!"))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        PlatformLoginRequest wrongReq =
                PlatformLoginRequest.builder().email(email).password("WrongPassword123!").build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .header("X-Forwarded-For", "1.1.1.1, 9.9.9.9")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongReq)))
                .andExpect(status().isUnauthorized());

        List<AuditEvent> events = auditEventRepository.findAll();
        AuditEvent latest =
                events.stream()
                        .filter(
                                e ->
                                        AuditEventType.LOGIN_FAILED.name().equals(e.getEventType())
                                                && email.equals(e.getDetails().get("email")))
                        .max(java.util.Comparator.comparing(AuditEvent::getCreatedAt))
                        .orElse(null);

        assertNotNull(latest);
        assertEquals("9.9.9.9", latest.getDetails().get("ip"));
    }

    @Test
    @DisplayName("Untrusted remote address ignores Forwarded-For and uses remoteAddr")
    void untrustedRemoteAddressIgnoresForwardedFor() throws Exception {
        String email = "untrusted-ip-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Untrusted")
                        .lastName("Test")
                        .passwordHash(passwordService.hash("CorrectPassword123!"))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        PlatformLoginRequest wrongReq =
                PlatformLoginRequest.builder().email(email).password("WrongPassword123!").build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .with(
                                        request -> {
                                            request.setRemoteAddr("8.8.8.8");
                                            return request;
                                        })
                                .header("X-Forwarded-For", "1.1.1.1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongReq)))
                .andExpect(status().isUnauthorized());

        List<AuditEvent> events = auditEventRepository.findAll();
        AuditEvent latest =
                events.stream()
                        .filter(
                                e ->
                                        AuditEventType.LOGIN_FAILED.name().equals(e.getEventType())
                                                && email.equals(e.getDetails().get("email")))
                        .max(java.util.Comparator.comparing(AuditEvent::getCreatedAt))
                        .orElse(null);

        assertNotNull(latest);
        assertEquals("8.8.8.8", latest.getDetails().get("ip"));
    }
}
