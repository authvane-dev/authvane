package com.company.uaa.service.client;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class ClientAuthenticatorTest {

    @Autowired private ClientAuthenticatorService clientAuthenticator;

    @Autowired private ClientManagementService clientManagementService;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    private App app1;
    private App app2;
    private AppManager owner1;
    private AppManager owner2;

    @BeforeEach
    void setUp() {
        owner1 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner1-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("One")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        owner2 =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner2-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Two")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner1.getId(),
                        "App One " + UUID.randomUUID(),
                        "app-one-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        owner2.getId(),
                        "App Two " + UUID.randomUUID(),
                        "app-two-" + UUID.randomUUID().toString().substring(0, 8));
    }

    private String basicAuthHeader(String clientId, String secret) {
        String raw = clientId + ":" + secret;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("08.4: Confidential client auth with correct credentials succeeds")
    void testConfidentialAuthSuccess() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest("Backend Service", ClientType.CONFIDENTIAL, null));

        String authHeader = basicAuthHeader(created.getClientId(), created.getClientSecret());
        AuthenticatedClient authenticated =
                clientAuthenticator.authenticateConfidential(app1.getId(), authHeader);

        assertNotNull(authenticated);
        assertEquals(created.getClientId(), authenticated.clientId());
        assertEquals(ClientType.CONFIDENTIAL, authenticated.clientType());
        assertEquals(app1.getId(), authenticated.appId());

        // Also test dispatching authenticate method
        AuthenticatedClient dispatched =
                clientAuthenticator.authenticate(app1.getId(), null, authHeader, null);
        assertNotNull(dispatched);
        assertEquals(created.getClientId(), dispatched.clientId());
    }

    @Test
    @DisplayName("08.4: Confidential client auth with wrong secret throws INVALID_CLIENT (401)")
    void testConfidentialAuthWrongSecret() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest("Backend Service", ClientType.CONFIDENTIAL, null));

        String authHeader = basicAuthHeader(created.getClientId(), "wrong-secret");
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticateConfidential(
                                        app1.getId(), authHeader));
        assertEquals(ErrorCode.INVALID_CLIENT, ex.getErrorCode());
    }

    @Test
    @DisplayName("08.4: Confidential client auth with unknown client throws INVALID_CLIENT (401)")
    void testConfidentialAuthUnknownClient() {
        String authHeader = basicAuthHeader("cl_nonexistentclient123", "secret");
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticateConfidential(
                                        app1.getId(), authHeader));
        assertEquals(ErrorCode.INVALID_CLIENT, ex.getErrorCode());
    }

    @Test
    @DisplayName(
            "08.4: Confidential client auth with client belonging to another app throws INVALID_CLIENT (401)")
    void testConfidentialAuthCrossAppIsolation() {
        var createdOnApp2 =
                clientManagementService.createClient(
                        app2.getId(),
                        owner2.getId(),
                        new CreateClientRequest("App2 Service", ClientType.CONFIDENTIAL, null));

        String authHeader =
                basicAuthHeader(createdOnApp2.getClientId(), createdOnApp2.getClientSecret());
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticateConfidential(
                                        app1.getId(), authHeader));
        assertEquals(ErrorCode.INVALID_CLIENT, ex.getErrorCode());
    }

    @Test
    @DisplayName("08.4: Confidential client auth on inactive client throws INVALID_CLIENT (401)")
    void testConfidentialAuthInactiveClient() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest("Backend Service", ClientType.CONFIDENTIAL, null));

        clientManagementService.disableClient(
                app1.getId(), owner1.getId(), created.getId().toString());

        String authHeader = basicAuthHeader(created.getClientId(), created.getClientSecret());
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticateConfidential(
                                        app1.getId(), authHeader));
        assertEquals(ErrorCode.INVALID_CLIENT, ex.getErrorCode());
    }

    @Test
    @DisplayName("08.4: Public client auth with allowed origin succeeds")
    void testPublicAuthSuccess() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest(
                                "SPA Web Client",
                                ClientType.PUBLIC,
                                List.of("https://app.example.com", "http://localhost:3000")));

        AuthenticatedClient authenticated =
                clientAuthenticator.authenticatePublic(
                        app1.getId(), created.getClientId(), "https://app.example.com");
        assertNotNull(authenticated);
        assertEquals(created.getClientId(), authenticated.clientId());
        assertEquals(ClientType.PUBLIC, authenticated.clientType());

        // Also test dispatching authenticate method
        AuthenticatedClient dispatched =
                clientAuthenticator.authenticate(
                        app1.getId(), created.getClientId(), null, "https://app.example.com");
        assertNotNull(dispatched);
        assertEquals(created.getClientId(), dispatched.clientId());
    }

    @Test
    @DisplayName("08.4: Public client auth without origin header (mobile client) succeeds")
    void testPublicAuthWithoutOriginSucceeds() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest(
                                "Mobile App Client",
                                ClientType.PUBLIC,
                                List.of("https://app.example.com")));

        AuthenticatedClient authenticated =
                clientAuthenticator.authenticatePublic(app1.getId(), created.getClientId(), null);
        assertNotNull(authenticated);
        assertEquals(created.getClientId(), authenticated.clientId());
    }

    @Test
    @DisplayName("08.4: Public client auth with disallowed origin throws ORIGIN_NOT_ALLOWED (403)")
    void testPublicAuthDisallowedOriginThrows403() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest(
                                "SPA Web Client",
                                ClientType.PUBLIC,
                                List.of("https://app.example.com")));

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticatePublic(
                                        app1.getId(),
                                        created.getClientId(),
                                        "https://evil.attacker.com"));
        assertEquals(ErrorCode.ORIGIN_NOT_ALLOWED, ex.getErrorCode());
    }

    @Test
    @DisplayName(
            "08.4: Public client auth on inactive or cross-app client throws INVALID_CLIENT (401)")
    void testPublicAuthInactiveOrCrossApp() {
        var created =
                clientManagementService.createClient(
                        app1.getId(),
                        owner1.getId(),
                        new CreateClientRequest(
                                "SPA Web Client",
                                ClientType.PUBLIC,
                                List.of("https://app.example.com")));

        // Cross-app
        ApiException exCross =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticatePublic(
                                        app2.getId(),
                                        created.getClientId(),
                                        "https://app.example.com"));
        assertEquals(ErrorCode.INVALID_CLIENT, exCross.getErrorCode());

        // Inactive
        clientManagementService.disableClient(
                app1.getId(), owner1.getId(), created.getId().toString());
        ApiException exInactive =
                assertThrows(
                        ApiException.class,
                        () ->
                                clientAuthenticator.authenticatePublic(
                                        app1.getId(),
                                        created.getClientId(),
                                        "https://app.example.com"));
        assertEquals(ErrorCode.INVALID_CLIENT, exInactive.getErrorCode());
    }
}
