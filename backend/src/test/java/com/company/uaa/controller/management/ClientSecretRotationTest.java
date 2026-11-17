package com.company.uaa.controller.management;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.client.ClientAuthenticatorService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
}
