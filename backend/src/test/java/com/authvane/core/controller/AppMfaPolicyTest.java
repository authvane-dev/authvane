package com.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class AppMfaPolicyTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;
    @Autowired private AuditEventRepository auditEventRepository;

    @Test
    void appManagerUpdatesMfaPolicyRecordsAuditAndDoesNotRevokeExistingSessions() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager owner =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("pol-app-owner-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("Pol")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        AppManager outsider =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("pol-app-out-" + suffix + "@example.com")
                                .firstName("Out")
                                .lastName("Sider")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(owner.getId(), "Pol App", "polmfa-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "pol-t-" + suffix, "Pol Tenant", false);
        String email = "pol-u-" + suffix + "@example.com";
        userRepository.saveAndFlush(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        String ownerToken = accessTokenIssuerService.issueForAppManager(owner).tokenValue();
        String outsiderToken = accessTokenIssuerService.issueForAppManager(outsider).tokenValue();
        String clientId = "console_" + app.getSlug();
        String tokenEndpoint = "/v1/" + app.getSlug() + "/auth/token";

        // Default policy is OPTIONAL
        mockMvc.perform(
                        get("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaPolicy").value("OPTIONAL"));

        // Existing user signs in under OPTIONAL and gets a refresh token
        MvcResult loginRes =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"password\",\"clientId\":\""
                                                        + clientId
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\",\"password\":\"Password123!\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String refreshToken =
                objectMapper
                        .readTree(loginRes.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        // Outsider cannot change policy
        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"mfaPolicy\":\"REQUIRED\"}"))
                .andExpect(status().isForbidden());

        // Owner changes policy to REQUIRED
        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"mfaPolicy\":\"REQUIRED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaPolicy").value("REQUIRED"));

        // Audit event recorded with mfaPolicy metadata
        List<AuditEvent> events = auditEventRepository.findAll();
        assertThat(events)
                .anySatisfy(
                        e -> {
                            assertThat(e.getEventType())
                                    .isEqualTo(AuditEventType.APP_UPDATED.name());
                            assertThat(e.getTargetId()).isEqualTo(app.getId());
                            assertThat(e.getDetails()).containsEntry("mfaPolicy", "REQUIRED");
                        });

        // Existing refresh token is NOT revoked
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"refresh_token\",\"clientId\":\""
                                                + clientId
                                                + "\",\"refreshToken\":\""
                                                + refreshToken
                                                + "\"}"))
                .andExpect(status().isOk());

        // Next password sign-in requires enrollment
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"password\",\"clientId\":\""
                                                + clientId
                                                + "\",\"email\":\""
                                                + email
                                                + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("mfa_enrollment_required"));
    }
}
