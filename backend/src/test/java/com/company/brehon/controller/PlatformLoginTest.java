package com.company.brehon.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.dto.PlatformLoginRequest;
import com.company.brehon.dto.TokenResponse;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.service.PasswordService;
import com.company.brehon.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformLoginTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private PasswordService passwordService;

    @Autowired private AuditEventRepository auditEventRepository;

    @Test
    @DisplayName("Successful login returns tokens and access token is valid for /api/v1/me")
    void testSuccessfulLogin() throws Exception {
        String email = "login-success-" + UUID.randomUUID() + "@example.com";
        String password = "SecurePassword123!";

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(email)
                                .firstName("Login")
                                .lastName("Success")
                                .passwordHash(passwordService.hash(password))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        PlatformLoginRequest loginReq =
                PlatformLoginRequest.builder().email(email).password(password).build();

        MvcResult result =
                mockMvc.perform(
                                post("/v1/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginReq)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andReturn();

        TokenResponse tokenResponse =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), TokenResponse.class);

        // Verify token against /api/v1/me
        mockMvc.perform(
                        get("/api/v1/me")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + tokenResponse.getAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("APP_MANAGER"))
                .andExpect(jsonPath("$.id").value(manager.getId().toString()))
                .andExpect(jsonPath("$.email").value(email));

        // Audit event recorded
        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                ae ->
                                        AuditEventType.LOGIN_SUCCEEDED
                                                .name()
                                                .equals(ae.getEventType())));
    }

    @Test
    @DisplayName("Unknown email and wrong password return identical 401 INVALID_CREDENTIALS error")
    void testInvalidCredentials() throws Exception {
        // 1. Unknown email
        PlatformLoginRequest unknownEmail =
                PlatformLoginRequest.builder()
                        .email("unknown-" + UUID.randomUUID() + "@example.com")
                        .password("SomePassword123!")
                        .build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(unknownEmail)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // 2. Known email with wrong password
        String email = "manager-wrongpass-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Wrong")
                        .lastName("Pass")
                        .passwordHash(passwordService.hash("CorrectPass123!"))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        PlatformLoginRequest wrongPass =
                PlatformLoginRequest.builder().email(email).password("IncorrectPass999!").build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // Audit event recorded
        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                ae ->
                                        AuditEventType.LOGIN_FAILED
                                                .name()
                                                .equals(ae.getEventType())));
    }

    @Test
    @DisplayName(
            "Unverified account returns 403 ACCOUNT_NOT_VERIFIED only when password is correct")
    void testUnverifiedAccount() throws Exception {
        String email = "unverified-" + UUID.randomUUID() + "@example.com";
        String correctPassword = "CorrectPass123!";

        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Unverified")
                        .lastName("Account")
                        .passwordHash(passwordService.hash(correctPassword))
                        .status(AppManagerStatus.PENDING_VERIFICATION)
                        .build());

        // Wrong password on unverified account still returns 401 invalid_credentials
        PlatformLoginRequest wrongPassReq =
                PlatformLoginRequest.builder().email(email).password("WrongPass123!").build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongPassReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));

        // Correct password on unverified account returns 403 account_not_verified
        PlatformLoginRequest correctPassReq =
                PlatformLoginRequest.builder().email(email).password(correctPassword).build();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(correctPassReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_not_verified"));
    }
}
