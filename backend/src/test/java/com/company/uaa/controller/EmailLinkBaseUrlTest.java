package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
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
class EmailLinkBaseUrlTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app;
    private AppManager owner;
    private String token;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("email-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Email")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Email Link App",
                        "el-app-" + UUID.randomUUID().toString().substring(0, 8));

        IssuedAccessToken issuedToken = accessTokenIssuer.issueForAppManager(owner);
        token = "Bearer " + issuedToken.tokenValue();
    }

    @Test
    @DisplayName(
            "12.1: Valid HTTPS and http://localhost emailLinkBaseUrl is saved and generates all 3 paths correctly")
    void testValidEmailLinkBaseUrl() throws Exception {
        UpdateAppRequest request =
                UpdateAppRequest.builder()
                        .emailLinkBaseUrl("https://auth.clientapp.com/login")
                        .build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailLinkBaseUrl").value("https://auth.clientapp.com/login"))
                .andExpect(
                        jsonPath("$.verifyEmailUrl")
                                .value("https://auth.clientapp.com/login/verify-email"))
                .andExpect(
                        jsonPath("$.resetPasswordUrl")
                                .value("https://auth.clientapp.com/login/reset-password"))
                .andExpect(
                        jsonPath("$.acceptInvitationUrl")
                                .value("https://auth.clientapp.com/login/accept-invitation"));

        // Also test localhost with port
        UpdateAppRequest localhostReq =
                UpdateAppRequest.builder().emailLinkBaseUrl("http://localhost:3000").build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(localhostReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailLinkBaseUrl").value("http://localhost:3000"))
                .andExpect(
                        jsonPath("$.verifyEmailUrl").value("http://localhost:3000/verify-email"));
    }

    @Test
    @DisplayName(
            "12.1: Insecure remote HTTP, URL with query, and URL with fragment are rejected (400 validation_failed)")
    void testInvalidEmailLinkBaseUrlsRejected() throws Exception {
        // 1. Remote HTTP
        UpdateAppRequest httpReq =
                UpdateAppRequest.builder()
                        .emailLinkBaseUrl("http://insecure.remote.com/auth")
                        .build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(httpReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // 2. URL with query parameter
        UpdateAppRequest queryReq =
                UpdateAppRequest.builder().emailLinkBaseUrl("https://app.com/auth?param=1").build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(queryReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        // 3. URL with fragment
        UpdateAppRequest fragmentReq =
                UpdateAppRequest.builder().emailLinkBaseUrl("https://app.com/auth#hash").build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(fragmentReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    @DisplayName("12.1: Blank emailLinkBaseUrl clears the value and falls back to console URLs")
    void testClearEmailLinkBaseUrl() throws Exception {
        // Set first
        UpdateAppRequest setReq =
                UpdateAppRequest.builder().emailLinkBaseUrl("https://mycompany.com").build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(setReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailLinkBaseUrl").value("https://mycompany.com"));

        // Now clear with empty string
        UpdateAppRequest clearReq = UpdateAppRequest.builder().emailLinkBaseUrl("").build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(clearReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailLinkBaseUrl").doesNotExist())
                .andExpect(
                        jsonPath(
                                "$.verifyEmailUrl",
                                containsString(app.getSlug() + "/verify-email")));
    }
}
