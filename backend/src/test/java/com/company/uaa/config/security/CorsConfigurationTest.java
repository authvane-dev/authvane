package com.company.uaa.config.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class CorsConfigurationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppRepository appRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UaaProperties uaaProperties;

    private App app;
    private final String clientOrigin = "https://app.client.com";
    private final String unauthorizedOrigin = "https://malicious.example.com";

    @BeforeEach
    void setUp() {
        app =
                appRepository.save(
                        App.builder()
                                .slug("cors-app-" + UUID.randomUUID())
                                .name("CORS Test App")
                                .status(AppStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Preflight from console origin to /api/v1/me passes, unauthorized origin fails")
    void testManagementApiCorsPreflight() throws Exception {
        String consoleOrigin = uaaProperties.getConsoleOrigin();

        // Console origin allowed
        mockMvc.perform(
                        options("/api/v1/me")
                                .header(HttpHeaders.ORIGIN, consoleOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, consoleOrigin));

        // Unauthorized origin rejected
        mockMvc.perform(
                        options("/api/v1/me")
                                .header(HttpHeaders.ORIGIN, unauthorizedOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Preflight from app public client allowed origin to /{appSlug}/auth/login passes")
    void testAppAuthCorsPreflight() throws Exception {
        clientRepository.save(
                Client.builder()
                        .app(app)
                        .clientId("web-client-" + UUID.randomUUID())
                        .clientType(ClientType.PUBLIC)
                        .name("Public Client")
                        .status(ClientStatus.ACTIVE)
                        .allowedOrigins(List.of(clientOrigin))
                        .builtIn(false)
                        .build());

        // Allowed client origin succeeds
        mockMvc.perform(
                        options("/" + app.getSlug() + "/auth/login")
                                .header(HttpHeaders.ORIGIN, clientOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, clientOrigin));

        // Unauthorized origin rejected
        mockMvc.perform(
                        options("/" + app.getSlug() + "/auth/login")
                                .header(HttpHeaders.ORIGIN, unauthorizedOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Preflight from INACTIVE client allowed origin is rejected")
    void testInactiveClientCorsRejected() throws Exception {
        clientRepository.save(
                Client.builder()
                        .app(app)
                        .clientId("inactive-client-" + UUID.randomUUID())
                        .clientType(ClientType.PUBLIC)
                        .name("Inactive Client")
                        .status(ClientStatus.INACTIVE)
                        .allowedOrigins(List.of("https://inactive.client.com"))
                        .builtIn(false)
                        .build());

        mockMvc.perform(
                        options("/" + app.getSlug() + "/auth/login")
                                .header(HttpHeaders.ORIGIN, "https://inactive.client.com")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }
}
