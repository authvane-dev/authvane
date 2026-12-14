package dev.authvane.core.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.dto.CreateClientRequest;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.service.AccessTokenIssuerService;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.IssuedAccessToken;
import dev.authvane.core.support.IntegrationTest;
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
                        options("/v1/" + app.getSlug() + "/auth/token")
                                .header("Origin", newOrigin)
                                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName(
            "Task 9: Valid allowedRedirectUris are stored unchanged; PATCH without field preserves list")
    void testAllowedRedirectUrisCreateAndPartialUpdate() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-redir-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Redirect")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Redirect App",
                        "redir-app-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        List<String> uris =
                List.of(
                        "http://localhost:4201/auth/callback/",
                        "http://127.0.0.1:8080/cb?mode=federated",
                        "https://app.example.com/auth/callback");

        String createBody =
                objectMapper.writeValueAsString(
                        java.util.Map.of(
                                "name",
                                "Federated SPA",
                                "clientType",
                                "PUBLIC",
                                "allowedOrigins",
                                List.of("http://localhost:4201"),
                                "allowedRedirectUris",
                                uris));

        String createdJson =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", app.getId())
                                        .header(HttpHeaders.AUTHORIZATION, token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(createBody))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.allowedRedirectUris", hasSize(3)))
                        .andExpect(
                                jsonPath("$.allowedRedirectUris[0]")
                                        .value("http://localhost:4201/auth/callback/"))
                        .andExpect(
                                jsonPath("$.allowedRedirectUris[1]")
                                        .value("http://127.0.0.1:8080/cb?mode=federated"))
                        .andExpect(
                                jsonPath("$.allowedRedirectUris[2]")
                                        .value("https://app.example.com/auth/callback"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        String clientId = objectMapper.readTree(createdJson).get("clientId").asText();

        // Update name only without allowedRedirectUris -> preserves existing list
        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/clients/{clientId}", app.getId(), clientId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Renamed SPA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed SPA"))
                .andExpect(jsonPath("$.allowedRedirectUris", hasSize(3)))
                .andExpect(
                        jsonPath("$.allowedRedirectUris[0]")
                                .value("http://localhost:4201/auth/callback/"));

        // Update allowedRedirectUris explicitly to a new list
        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/clients/{clientId}", app.getId(), clientId)
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                java.util.Map.of(
                                                        "allowedRedirectUris",
                                                        List.of("https://app.example.com/v2/cb")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedRedirectUris", hasSize(1)))
                .andExpect(
                        jsonPath("$.allowedRedirectUris[0]")
                                .value("https://app.example.com/v2/cb"));
    }

    @Test
    @DisplayName("Task 9: Invalid allowedRedirectUris are rejected with 400 validation_failed")
    void testInvalidAllowedRedirectUrisRejected() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-redir-inv-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("RedirectInv")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Redirect Inv App",
                        "redir-inv-" + UUID.randomUUID().toString().substring(0, 8));
        String token = issuePlatformToken(owner);

        List<String> invalidUris =
                List.of(
                        "http://example.com/callback",
                        "https://example.com/callback#frag",
                        "https://example.com/callback#",
                        "/relative/callback",
                        "https://example.com/" + "a".repeat(1990));

        for (String badUri : invalidUris) {
            String body =
                    objectMapper.writeValueAsString(
                            java.util.Map.of(
                                    "name", "Invalid Redirect Client",
                                    "clientType", "CONFIDENTIAL",
                                    "allowedRedirectUris", List.of(badUri)));
            mockMvc.perform(
                            post("/api/v1/apps/{appId}/clients", app.getId())
                                    .header(HttpHeaders.AUTHORIZATION, token)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_failed"));
        }

        // >20 redirect URIs rejected
        List<String> twentyOne =
                java.util.stream.IntStream.range(0, 21)
                        .mapToObj(i -> "https://example.com/cb-" + i)
                        .toList();
        String tooManyBody =
                objectMapper.writeValueAsString(
                        java.util.Map.of(
                                "name", "Too Many Redirects",
                                "clientType", "CONFIDENTIAL",
                                "allowedRedirectUris", twentyOne));
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/clients", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(tooManyBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }
}
