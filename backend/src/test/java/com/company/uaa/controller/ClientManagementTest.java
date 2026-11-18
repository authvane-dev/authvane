package com.company.uaa.controller.management;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class ClientManagementTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private String issuePlatformToken(AppManager manager) {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(manager);
        return "Bearer " + token.tokenValue();
    }

    @Test
    @DisplayName(
            "08.1: CONFIDENTIAL client returns secret only on creation; plaintext secret is not in DB or subsequent GET")
    void testConfidentialClientCreationAndRetrieval() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-cl-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Client")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Client App 1",
                        "cl-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        CreateClientRequest request =
                new CreateClientRequest("Backend Service", ClientType.CONFIDENTIAL, null);

        String createRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.clientSecret").isNotEmpty())
                        .andExpect(jsonPath("$.clientId").isNotEmpty())
                        .andExpect(jsonPath("$.clientType").value("CONFIDENTIAL"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String rawSecret = objectMapper.readTree(createRes).get("clientSecret").asText();
        String clientId = objectMapper.readTree(createRes).get("clientId").asText();

        // Verify DB: hash is stored, plaintext is NOT stored
        Client client = clientRepository.findByClientId(clientId).orElseThrow();
        assertNotEquals(rawSecret, client.getClientSecretHash());
        assertNotNull(client.getClientSecretHash());

        // Subsequent GET: clientSecret is never returned
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/clients/{clientId}", app.getId(), clientId)
                                .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientSecret").doesNotExist());
    }

    @Test
    @DisplayName("08.1: PUBLIC client does not receive secret on creation")
    void testPublicClientCreation() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-pub-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Public")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Client App 2",
                        "pub-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        CreateClientRequest request =
                new CreateClientRequest(
                        "SPA Client",
                        ClientType.PUBLIC,
                        List.of("https://spa.example.com", "http://localhost:3000"));

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientSecret", nullValue()))
                .andExpect(jsonPath("$.allowedOrigins", hasSize(2)));
    }

    @Test
    @DisplayName(
            "08.1: Invalid origins (HTTP non-localhost, with path or query) return 400 Bad Request")
    void testInvalidOriginsRejected() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-inv-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Invalid")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Client App 3",
                        "inv-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        // HTTP non-localhost
        CreateClientRequest req1 =
                new CreateClientRequest(
                        "Insecure", ClientType.PUBLIC, List.of("http://example.com"));
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isBadRequest());

        // HTTPS with path
        CreateClientRequest req2 =
                new CreateClientRequest(
                        "WithPath", ClientType.PUBLIC, List.of("https://example.com/callback"));
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("08.1: Accessing client of another app returns 403 Forbidden")
    void testAccessOtherAppClientForbidden() throws Exception {
        AppManager owner1 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-iso1-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("One")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app1 =
                appProvisioningService.createApp(
                        owner1.getId(),
                        "Iso App 1",
                        "iso-app-" + UUID.randomUUID().toString().substring(0, 8));

        AppManager owner2 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-iso2-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Two")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app2 =
                appProvisioningService.createApp(
                        owner2.getId(),
                        "Iso App 2",
                        "iso-app-" + UUID.randomUUID().toString().substring(0, 8));

        // Create client in app2
        Client client2 =
                clientRepository.save(
                        Client.builder()
                                .app(app2)
                                .clientId("cl_test_" + UUID.randomUUID().toString().substring(0, 8))
                                .name("App2 Client")
                                .clientType(ClientType.PUBLIC)
                                .build());

        String owner1Token = issuePlatformToken(owner1);

        // Owner1 attempts to access client2 through app1 -> 403
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/clients/{clientId}",
                                        app1.getId(),
                                        client2.getClientId())
                                .header(HttpHeaders.AUTHORIZATION, owner1Token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("08.1: Adding allowed origin reflects in CORS preflight check")
    void testCorsPreflightAfterAddingOrigin() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-cors-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Cors")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Cors App",
                        "cors-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        String newOrigin =
                "https://frontend-" + UUID.randomUUID().toString().substring(0, 8) + ".company.com";

        // Create client with new origin
        CreateClientRequest request =
                new CreateClientRequest("Web Client", ClientType.PUBLIC, List.of(newOrigin));

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        // Perform CORS preflight request with that origin
        mockMvc.perform(
                        options("/" + app.getSlug() + "/auth/login")
                                .header("Origin", newOrigin)
                                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk());
    }
}
