package com.company.uaa.controller.service;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.client.ClientManagementService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
class ServiceAuthenticationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private ClientManagementService clientManagementService;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    private App app1;
    private App app2;
    private AppManager owner;
    private String confidentialClientId;
    private String confidentialClientSecret;
    private String publicClientId;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-svc-" + UUID.randomUUID() + "@example.com")
                                .firstName("Service")
                                .lastName("Tester")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Service Test App 1",
                        "svc-app1-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Service Test App 2",
                        "svc-app2-" + UUID.randomUUID().toString().substring(0, 8));

        var conf =
                clientManagementService.createClient(
                        app1.getId(),
                        owner.getId(),
                        new CreateClientRequest(
                                "Confidential Service", ClientType.CONFIDENTIAL, null));
        confidentialClientId = conf.getClientId();
        confidentialClientSecret = conf.getClientSecret();

        var pub =
                clientManagementService.createClient(
                        app1.getId(),
                        owner.getId(),
                        new CreateClientRequest(
                                "Public Client",
                                ClientType.PUBLIC,
                                List.of("https://app.example.com")));
        publicClientId = pub.getClientId();
    }

    private String basicAuth(String clientId, String secret) {
        String raw = clientId + ":" + secret;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("09.1: Valid confidential client credentials can access service endpoints")
    void testValidConfidentialCredentials() throws Exception {
        mockMvc.perform(
                        get("/{appSlug}/service/role-permissions", app1.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(confidentialClientId, confidentialClientSecret))
                                .param("roleIds", UUID.randomUUID().toString()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName(
            "09.1: Public client attempting Basic auth on service endpoint gets 401 with WWW-Authenticate header")
    void testPublicClientRejected() throws Exception {
        mockMvc.perform(
                        get("/{appSlug}/service/role-permissions", app1.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(publicClientId, "any-password"))
                                .param("roleIds", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.code").value("invalid_client"));
    }

    @Test
    @DisplayName("09.1: Confidential client with wrong secret gets 401")
    void testWrongSecretRejected() throws Exception {
        mockMvc.perform(
                        get("/{appSlug}/service/role-permissions", app1.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(confidentialClientId, "incorrect-secret"))
                                .param("roleIds", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_client"));
    }

    @Test
    @DisplayName("09.1: Client from another app gets 401")
    void testCrossAppClientRejected() throws Exception {
        mockMvc.perform(
                        get("/{appSlug}/service/role-permissions", app2.getSlug())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        basicAuth(confidentialClientId, confidentialClientSecret))
                                .param("roleIds", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_client"));
    }

    @Test
    @DisplayName("09.1: Bearer token sent to service endpoint gets 401")
    void testBearerTokenRejected() throws Exception {
        var token = accessTokenIssuer.issueForAppManager(owner);

        mockMvc.perform(
                        get("/{appSlug}/service/role-permissions", app1.getSlug())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue())
                                .param("roleIds", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.code").value("invalid_client"));
    }
}
