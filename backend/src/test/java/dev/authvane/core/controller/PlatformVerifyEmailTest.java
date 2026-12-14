package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.dto.VerifyEmailRequest;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.VerificationTokenType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.service.VerificationOwner;
import dev.authvane.core.service.VerificationTokenService;
import dev.authvane.core.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformVerifyEmailTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private VerificationTokenService verificationTokenService;

    @Test
    @DisplayName("Valid verification token activates AppManager and returns 204 No Content")
    void testValidTokenVerification() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("verify-" + UUID.randomUUID() + "@example.com")
                                .firstName("Verify")
                                .lastName("Me")
                                .passwordHash("hash")
                                .status(AppManagerStatus.PENDING_VERIFICATION)
                                .build());

        String rawToken =
                verificationTokenService.issue(
                        VerificationTokenType.EMAIL_VERIFICATION,
                        new VerificationOwner.AppManagerOwner(manager.getId()));

        VerifyEmailRequest request = VerifyEmailRequest.builder().token(rawToken).build();

        mockMvc.perform(
                        post("/v1/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        AppManager updated = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(AppManagerStatus.ACTIVE, updated.getStatus());
        assertNotNull(updated.getEmailVerifiedAt());

        // Consumed token cannot be reused
        mockMvc.perform(
                        post("/v1/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }

    @Test
    @DisplayName("Invalid token returns 400 Bad Request")
    void testInvalidTokenReturns400() throws Exception {
        VerifyEmailRequest request =
                VerifyEmailRequest.builder().token("non-existent-token-abc").build();

        mockMvc.perform(
                        post("/v1/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }
}
