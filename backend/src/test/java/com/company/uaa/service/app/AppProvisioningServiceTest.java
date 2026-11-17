package com.company.uaa.service.app;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AppProvisioningServiceTest {

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AppRepository appRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppMembershipRepository appMembershipRepository;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private ClientRepository clientRepository;

    private AppManager manager;

    @BeforeEach
    void setUp() {
        manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("prov-manager-" + UUID.randomUUID() + "@example.com")
                                .firstName("Prov")
                                .lastName("Manager")
                                .passwordHash("argon2-hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName(
            "createApp provisions App, primary owner membership, active signing key, and built-in console client")
    void testCreateAppSuccess() {
        String slug = "my-prov-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(manager.getId(), "My Provisioned App", slug);

        assertNotNull(app.getId());
        assertEquals(AppStatus.ACTIVE, app.getStatus());

        // Check membership
        List<AppMembership> memberships = appMembershipRepository.findByAppId(app.getId());
        assertEquals(1, memberships.size());
        AppMembership membership = memberships.get(0);
        assertTrue(membership.isPrimaryOwner());
        assertEquals(AppMembershipStatus.ACTIVE, membership.getStatus());
        assertEquals(manager.getId(), membership.getAppManager().getId());

        // Check active signing key
        SigningKey signingKey =
                signingKeyRepository
                        .findByAppIdAndStatus(app.getId(), SigningKeyStatus.ACTIVE)
                        .orElseThrow();
        assertEquals("RS256", signingKey.getAlgorithm());

        // Check built-in console client
        Client client = clientRepository.findByClientId("console_" + slug).orElseThrow();
        assertTrue(client.isBuiltIn());
        assertEquals(ClientType.PUBLIC, client.getClientType());
        assertEquals(ClientStatus.ACTIVE, client.getStatus());
    }

    @Test
    @DisplayName("Reserved or invalid slug throws INVALID_SLUG")
    void testReservedOrInvalidSlug() {
        ApiException ex1 =
                assertThrows(
                        ApiException.class,
                        () ->
                                appProvisioningService.createApp(
                                        manager.getId(), "Admin App", "admin"));
        assertEquals(ErrorCode.INVALID_SLUG, ex1.getErrorCode());

        ApiException ex2 =
                assertThrows(
                        ApiException.class,
                        () ->
                                appProvisioningService.createApp(
                                        manager.getId(), "Bad Slug App", "Invalid_Slug"));
        assertEquals(ErrorCode.INVALID_SLUG, ex2.getErrorCode());
    }

    @Test
    @DisplayName("Existing slug throws SLUG_TAKEN")
    void testDuplicateSlug() {
        String slug = "dup-app-" + UUID.randomUUID().toString().substring(0, 8);
        appProvisioningService.createApp(manager.getId(), "App One", slug);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> appProvisioningService.createApp(manager.getId(), "App Two", slug));
        assertEquals(ErrorCode.SLUG_TAKEN, ex.getErrorCode());
    }
}
