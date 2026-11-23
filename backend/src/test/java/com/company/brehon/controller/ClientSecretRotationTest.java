package com.company.brehon.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.dto.CreateClientRequest;
import com.company.brehon.model.App;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.model.AuditEvent;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.Client;
import com.company.brehon.model.ClientType;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.repository.ClientRepository;
import com.company.brehon.service.AccessTokenIssuerService;
import com.company.brehon.service.AppProvisioningService;
import com.company.brehon.service.ClientAuthenticatorService;
import com.company.brehon.service.IssuedAccessToken;
import com.company.brehon.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class ClientSecretRotationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private ClientAuthenticatorService clientAuthenticator;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    private String basicAuthHeader(String clientId, String secret) {
        String pair = clientId + ":" + secret;
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "08.2: Rotating secret invalidates old secret immediately; new secret succeeds authentication")
    void testRotateSecretSuccess() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-rot-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Rotate")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Rotate App",
                        "rot-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // 1. Create confidential client
        CreateClientRequest request =
                new CreateClientRequest("Confidential Service", ClientType.CONFIDENTIAL, null);
        String createRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String oldSecret = objectMapper.readTree(createRes).get("clientSecret").asText();
        String clientId = objectMapper.readTree(createRes).get("clientId").asText();

        // 2. Old secret authenticates successfully
        assertDoesNotThrow(
                () ->
                        clientAuthenticator.authenticateConfidential(
                                app.getId(), basicAuthHeader(clientId, oldSecret)));

        // 3. Rotate secret
        String rotateRes =
                mockMvc.perform(
                                post(
                                                "/api/v1/apps/{appId}/clients/{clientId}/rotate-secret",
                                                app.getId(),
                                                clientId)
                                        .header(HttpHeaders.AUTHORIZATION, token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.clientSecret").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String newSecret = objectMapper.readTree(rotateRes).get("clientSecret").asText();
        assertNotEquals(oldSecret, newSecret);

        // 4. Old secret now fails authentication
        assertThrows(
                Exception.class,
                () ->
                        clientAuthenticator.authenticateConfidential(
                                app.getId(), basicAuthHeader(clientId, oldSecret)));

        // 5. New secret succeeds authentication
        assertDoesNotThrow(
                () ->
                        clientAuthenticator.authenticateConfidential(
                                app.getId(), basicAuthHeader(clientId, newSecret)));
    }

    @Test
    @DisplayName("08.2: Rotating secret for PUBLIC client returns 400 Bad Request")
    void testRotateSecretPublicClientRejected() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-pubrot-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("PublicRotate")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Public Rotate App",
                        "pubrot-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        Client publicClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("cl_pub_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(ClientType.PUBLIC)
                                .build());

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/clients/{clientId}/rotate-secret",
                                        app.getId(),
                                        publicClient.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "CLI-04: HTTP-level secret rotation validates old secret fails service API with 401 invalid_client, new secret succeeds, and audit event is recorded")
    void testRotateSecretHttpLevelVerification() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-httprot-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("HttpRotate")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Http Rotate App",
                        "httprot-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // 1. Create confidential client
        CreateClientRequest request =
                new CreateClientRequest("Service Client", ClientType.CONFIDENTIAL, null);
        String createRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String oldSecret = objectMapper.readTree(createRes).get("clientSecret").asText();
        String clientId = objectMapper.readTree(createRes).get("clientId").asText();
        UUID clientDbId = UUID.fromString(objectMapper.readTree(createRes).get("id").asText());

        String permissionsPayload =
                """
                [
                  {
                    "name": "invoice:read",
                    "group": "Invoices"
                  }
                ]
                """;

        // 2. Initial sync with old secret succeeds (200 OK)
        mockMvc.perform(
                        put("/v1/{slug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuthHeader(clientId, oldSecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(permissionsPayload))
                .andExpect(status().isOk());

        // 3. Rotate secret
        String rotateRes =
                mockMvc.perform(
                                post(
                                                "/api/v1/apps/{appId}/clients/{clientId}/rotate-secret",
                                                app.getId(),
                                                clientId)
                                        .header(HttpHeaders.AUTHORIZATION, token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.clientSecret").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String newSecret = objectMapper.readTree(rotateRes).get("clientSecret").asText();
        assertNotEquals(oldSecret, newSecret);

        // 4. Same sync request with old secret returns 401 and invalid_client code
        mockMvc.perform(
                        put("/v1/{slug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuthHeader(clientId, oldSecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(permissionsPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_client"));

        // 5. Same sync request with new secret succeeds (200 OK)
        mockMvc.perform(
                        put("/v1/{slug}/service/permissions", app.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuthHeader(clientId, newSecret))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(permissionsPayload))
                .andExpect(status().isOk());

        // 6. Audit event CLIENT_SECRET_ROTATED with targetId equal to client id exists
        List<AuditEvent> auditEvents =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId());
        boolean auditFound =
                auditEvents.stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.CLIENT_SECRET_ROTATED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && clientDbId.equals(e.getTargetId()));
        assertTrue(
                auditFound,
                "Expected CLIENT_SECRET_ROTATED audit event for client id " + clientDbId);
    }
}
