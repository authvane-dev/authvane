package dev.authvane.core.config.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.support.IntegrationTest;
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

    @Autowired private AuthvaneProperties authvaneProperties;

    @Autowired private AuthvaneCorsConfigurationSource corsConfigurationSource;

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
        String consoleOrigin = authvaneProperties.getConsoleOrigin();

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
    @DisplayName(
            "Preflight from app public client allowed origin and console origin to /v1/{appSlug}/auth/token passes")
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
                        options("/v1/" + app.getSlug() + "/auth/token")
                                .header(HttpHeaders.ORIGIN, clientOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, clientOrigin));

        // Console origin also succeeds
        String consoleOrigin = authvaneProperties.getConsoleOrigin();
        mockMvc.perform(
                        options("/v1/" + app.getSlug() + "/auth/token")
                                .header(HttpHeaders.ORIGIN, consoleOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, consoleOrigin));

        // Unauthorized origin rejected
        mockMvc.perform(
                        options("/v1/" + app.getSlug() + "/auth/token")
                                .header(HttpHeaders.ORIGIN, unauthorizedOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Service-to-service endpoints return null CORS config")
    void testServiceEndpointsCorsDisabled() {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest(
                        "PUT", "/v1/" + app.getSlug() + "/service/permissions");
        org.junit.jupiter.api.Assertions.assertNull(
                corsConfigurationSource.getCorsConfiguration(request));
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
                        options("/v1/" + app.getSlug() + "/auth/token")
                                .header(HttpHeaders.ORIGIN, "https://inactive.client.com")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "Preflight and GET to /v1/{appSlug}/auth/providers allowed for public client origin")
    void testFederatedProvidersListCorsPreflight() throws Exception {
        clientRepository.save(
                Client.builder()
                        .app(app)
                        .clientId("pub-providers-" + UUID.randomUUID())
                        .clientType(ClientType.PUBLIC)
                        .name("Providers Client")
                        .status(ClientStatus.ACTIVE)
                        .allowedOrigins(List.of(clientOrigin))
                        .builtIn(false)
                        .build());

        mockMvc.perform(
                        options("/v1/" + app.getSlug() + "/auth/providers")
                                .header(HttpHeaders.ORIGIN, clientOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, clientOrigin));

        mockMvc.perform(
                        options("/v1/" + app.getSlug() + "/auth/providers")
                                .header(HttpHeaders.ORIGIN, unauthorizedOrigin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }
}
