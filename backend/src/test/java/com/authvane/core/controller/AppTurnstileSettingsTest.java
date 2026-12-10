package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.dto.AppTurnstileRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class AppTurnstileSettingsTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private AccessTokenIssuerService accessTokenIssuer;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;

    @BeforeEach
    void setUp() {
        authvaneProperties.getTurnstile().setSecretKey("");
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getTurnstile().setSecretKey("");
    }

    @Test
    @DisplayName(
            "PUT requires instance keys, stores encrypted secret, never returns secret, and DELETE clears keys with audit events")
    void configureAndRemoveAppTurnstile() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Owner")
                                .passwordHash(passwordService.hash("OwnerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Settings App",
                        "set-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = accessTokenIssuer.issueForAppManager(owner).tokenValue();

        AppTurnstileRequest req =
                AppTurnstileRequest.builder()
                        .siteKey("  1x00000000000000000000AA  ")
                        .secretKey("  1x0000000000000000000000000000000AA  ")
                        .build();

        // 1. Without instance keys -> 400 validation_failed
        mockMvc.perform(
                        put("/api/v1/apps/{appId}/turnstile", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(
                        jsonPath("$.detail").value("Configure the instance Turnstile keys first."));

        // 2. With instance keys -> 204, stored encrypted, site key trimmed, secret not returned
        authvaneProperties.getTurnstile().setSecretKey("instance-secret");
        mockMvc.perform(
                        put("/api/v1/apps/{appId}/turnstile", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isNoContent());

        App reloaded = appRepository.findById(app.getId()).orElseThrow();
        assertEquals("1x00000000000000000000AA", reloaded.getTurnstileSiteKey());
        assertNotNull(reloaded.getTurnstileSecretKeyEncrypted());
        assertNotEquals(
                "1x0000000000000000000000000000000AA", reloaded.getTurnstileSecretKeyEncrypted());

        mockMvc.perform(
                        get("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnstileSiteKey").value("1x00000000000000000000AA"))
                .andExpect(jsonPath("$.turnstileEnabled").value(true))
                .andExpect(jsonPath("$.turnstileSecretKey").doesNotExist());

        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.APP_UPDATED.name().equals(e.getEventType())
                                                && app.getId().equals(e.getTargetId())
                                                && "ENABLED"
                                                        .equals(e.getDetails().get("turnstile"))));

        // 3. DELETE clears keys and records DISABLED
        mockMvc.perform(
                        delete("/api/v1/apps/{appId}/turnstile", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        App cleared = appRepository.findById(app.getId()).orElseThrow();
        assertNull(cleared.getTurnstileSiteKey());
        assertNull(cleared.getTurnstileSecretKeyEncrypted());

        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.APP_UPDATED.name().equals(e.getEventType())
                                                && app.getId().equals(e.getTargetId())
                                                && "DISABLED"
                                                        .equals(e.getDetails().get("turnstile"))));

        // 4. Unrelated manager -> 403
        AppManager outsider =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("outsider-" + UUID.randomUUID() + "@example.com")
                                .firstName("Out")
                                .lastName("Sider")
                                .passwordHash(passwordService.hash("OutPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        String outsiderToken = accessTokenIssuer.issueForAppManager(outsider).tokenValue();
        mockMvc.perform(
                        put("/api/v1/apps/{appId}/turnstile", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }
}
