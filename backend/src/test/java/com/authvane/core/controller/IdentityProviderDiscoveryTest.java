package com.authvane.core.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IdentityProviderCommunicationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.OidcDiscoveryDocument;
import com.authvane.core.service.PasswordService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class IdentityProviderDiscoveryTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private PasswordService passwordService;
    @Autowired private AccessTokenIssuerService accessTokenIssuer;
    @Autowired private IdentityProviderRepository identityProviderRepository;

    @MockitoBean private IdentityProviderHttpClient httpClient;

    private App app;
    private String managerToken;

    @BeforeEach
    void setUp() {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        app =
                appProvisioningService.createApp(
                        manager.getId(),
                        "Discovery App",
                        "disc-app-" + UUID.randomUUID().toString().substring(0, 8));
        managerToken = "Bearer " + accessTokenIssuer.issueForAppManager(manager).tokenValue();
    }

    @Test
    @DisplayName("Valid HTTPS issuer returns discovery endpoints without saving a provider")
    void validIssuerReturnsDiscoveryEndpoints() throws Exception {
        when(httpClient.fetchDiscovery("https://accounts.google.com/.well-known/openid-configuration"))
                .thenReturn(
                        new OidcDiscoveryDocument(
                                "https://accounts.google.com",
                                "https://accounts.google.com/o/oauth2/v2/auth",
                                "https://oauth2.googleapis.com/token",
                                "https://www.googleapis.com/oauth2/v3/certs",
                                null));

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers/discovery", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("issuer", "https://accounts.google.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("https://accounts.google.com"))
                .andExpect(
                        jsonPath("$.authorizationEndpoint")
                                .value("https://accounts.google.com/o/oauth2/v2/auth"))
                .andExpect(
                        jsonPath("$.tokenEndpoint")
                                .value("https://oauth2.googleapis.com/token"))
                .andExpect(
                        jsonPath("$.jwksUri")
                                .value("https://www.googleapis.com/oauth2/v3/certs"))
                .andExpect(jsonPath("$.endSessionEndpoint").doesNotExist());

        verify(httpClient)
                .fetchDiscovery("https://accounts.google.com/.well-known/openid-configuration");
        org.junit.jupiter.api.Assertions.assertTrue(
                identityProviderRepository.findAllByAppIdOrderByCreatedAtAsc(app.getId()).isEmpty());
    }

    @Test
    @DisplayName("HTTP issuer is rejected with 400 validation_failed without a network call")
    void httpIssuerRejectedWithoutNetworkCall() throws Exception {
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers/discovery", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("issuer", "http://accounts.google.com"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        verifyNoInteractions(httpClient);
    }

    @Test
    @DisplayName("Issuer mismatch and communication failure both return 400 validation_failed")
    void mismatchAndCommunicationFailureReturnValidationFailed() throws Exception {
        when(httpClient.fetchDiscovery("https://idp.example.com/.well-known/openid-configuration"))
                .thenReturn(
                        new OidcDiscoveryDocument(
                                "https://other-issuer.example.com",
                                "https://idp.example.com/auth",
                                "https://idp.example.com/token",
                                "https://idp.example.com/jwks",
                                null));

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers/discovery", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("issuer", "https://idp.example.com"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        when(httpClient.fetchDiscovery(anyString()))
                .thenThrow(new IdentityProviderCommunicationException("Timed out"));

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/identity-providers/discovery", app.getId())
                                .header(HttpHeaders.AUTHORIZATION, managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of("issuer", "https://idp.example.com"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.detail").value("Could not load the discovery document"));
    }
}
