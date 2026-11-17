package com.company.uaa.controller.platform;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.RefreshTokenRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.SessionSubject;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class PlatformRefreshLogoutTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RefreshTokenService refreshTokenService;

    private AppManager manager;

    @BeforeEach
    void setUp() {
        manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("refresh-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Ref")
                                .lastName("Mgr")
                                .passwordHash("hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Platform token refresh returns new access and refresh token pair")
    void testPlatformRefresh() throws Exception {
        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));

        RefreshTokenRequest request =
                RefreshTokenRequest.builder().refreshToken(rawRefreshToken).build();

        MvcResult result =
                mockMvc.perform(
                                post("/platform/auth/refresh")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andReturn();

        TokenResponse response =
                objectMapper.readValue(
                        result.getResponse().getContentAsString(), TokenResponse.class);
        assertNotEquals(rawRefreshToken, response.getRefreshToken());
        assertNotNull(response.getAccessToken());
    }

    @Test
    @DisplayName(
            "Logout revokes session; subsequent refresh with same token returns 401 INVALID_GRANT")
    void testPlatformLogout() throws Exception {
        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.AppManagerSession(manager.getId()));

        RefreshTokenRequest request =
                RefreshTokenRequest.builder().refreshToken(rawRefreshToken).build();

        // 1. Logout
        mockMvc.perform(
                        post("/platform/auth/logout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        // 2. Refresh fails
        mockMvc.perform(
                        post("/platform/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }

    @Test
    @DisplayName(
            "App user's refresh token is rejected at platform refresh endpoint with 401 INVALID_GRANT")
    void testAppUserTokenRejectedOnPlatform() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("user-app-" + UUID.randomUUID())
                                .name("App")
                                .status(AppStatus.ACTIVE)
                                .build());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("tenant-" + UUID.randomUUID())
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("User")
                                .lastName("One")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());

        String userRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.UserSession(
                                user.getId(), app.getId(), tenant.getId(), client.getId()));

        RefreshTokenRequest request =
                RefreshTokenRequest.builder().refreshToken(userRefreshToken).build();

        mockMvc.perform(
                        post("/platform/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));
    }
}
