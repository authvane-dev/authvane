package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.VerificationTokenType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.token.VerificationOwner;
import com.company.uaa.service.token.VerificationTokenService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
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
                        post("/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        AppManager updated = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(AppManagerStatus.ACTIVE, updated.getStatus());
        assertNotNull(updated.getEmailVerifiedAt());

        // Consumed token cannot be reused
        mockMvc.perform(
                        post("/platform/auth/verify-email")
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
                        post("/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_token"));
    }
}
