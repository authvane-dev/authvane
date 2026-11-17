package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.RefreshTokenRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.model.entity.RefreshToken;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AuditEventRepository;
import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.service.PasswordService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformRefreshReuseDetectionTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private PasswordService passwordService;

    private AppManager manager;
    private String rawPassword = "PlatformPass123!";

    @BeforeEach
    void setUp() {
        manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("reuse-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Reuse")
                                .lastName("Mgr")
                                .passwordHash(passwordService.hash(rawPassword))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
    }

    private TokenResponse loginPlatform() throws Exception {
        PlatformLoginRequest request = new PlatformLoginRequest(manager.getEmail(), rawPassword);
        MvcResult result =
                mockMvc.perform(
                                post("/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readValue(
                result.getResponse().getContentAsString(), TokenResponse.class);
    }

    @Test
    @DisplayName("Reused refresh token revokes whole family over HTTP in platform auth")
    void reusedRefreshTokenRevokesWholeFamilyOverHttp() throws Exception {
        // 1. POST /platform/auth/login -> get T1
        TokenResponse loginResp = loginPlatform();
        String t1 = loginResp.getRefreshToken();
        assertNotNull(t1);

        // 2. POST /platform/auth/refresh with T1 -> get T2
        RefreshTokenRequest refreshReq1 = RefreshTokenRequest.builder().refreshToken(t1).build();

        MvcResult result2 =
                mockMvc.perform(
                                post("/platform/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(refreshReq1)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse refreshResp1 =
                objectMapper.readValue(
                        result2.getResponse().getContentAsString(), TokenResponse.class);
        String t2 = refreshResp1.getRefreshToken();
        assertNotNull(t2);
        assertNotEquals(t1, t2);

        // 3. Re-refresh with T1 -> 401, code = invalid_grant
        mockMvc.perform(
                        post("/platform/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // 4. Refresh with T2 -> 401, code = invalid_grant
        RefreshTokenRequest refreshReq2 = RefreshTokenRequest.builder().refreshToken(t2).build();

        mockMvc.perform(
                        post("/platform/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(refreshReq2)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // 5. All rows in token family have revoked_reason = REUSE_DETECTED
        List<RefreshToken> tokens = refreshTokenRepository.findAll();
        List<RefreshToken> managerTokens =
                tokens.stream()
                        .filter(
                                t ->
                                        t.getAppManager() != null
                                                && t.getAppManager()
                                                        .getId()
                                                        .equals(manager.getId()))
                        .toList();
        assertFalse(managerTokens.isEmpty());
        for (RefreshToken rt : managerTokens) {
            assertEquals(RevocationReason.REUSE_DETECTED, rt.getRevokedReason());
            assertNotNull(rt.getRevokedAt());
        }

        // 6. audit_events table contains a row with event_type = REFRESH_TOKEN_REUSE_DETECTED
        List<AuditEvent> auditEvents = auditEventRepository.findAll();
        boolean hasReuseAudit =
                auditEvents.stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.REFRESH_TOKEN_REUSE_DETECTED
                                                .name()
                                                .equals(e.getEventType()));
        assertTrue(
                hasReuseAudit,
                "Expected an audit event with event_type REFRESH_TOKEN_REUSE_DETECTED");
    }
}
