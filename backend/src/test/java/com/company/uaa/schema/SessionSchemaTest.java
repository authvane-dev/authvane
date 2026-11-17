package com.company.uaa.schema;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.support.IntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class SessionSchemaTest {

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private TransactionTemplate transactionTemplate;

    private App createApp() {
        return appRepository.save(
                App.builder()
                        .slug("app-" + UUID.randomUUID())
                        .name("Session App")
                        .status(AppStatus.ACTIVE)
                        .build());
    }

    private Tenant createTenant(App app) {
        return tenantRepository.save(
                Tenant.builder()
                        .app(app)
                        .slug("tenant-" + UUID.randomUUID())
                        .name("Session Tenant")
                        .status(TenantStatus.ACTIVE)
                        .build());
    }

    private Client createClient(App app) {
        return clientRepository.save(
                Client.builder()
                        .app(app)
                        .clientId("client-" + UUID.randomUUID())
                        .clientType(ClientType.PUBLIC)
                        .name("Session Client")
                        .status(ClientStatus.ACTIVE)
                        .build());
    }

    private User createUser(App app, Tenant tenant) {
        return userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("user-" + UUID.randomUUID() + "@example.com")
                        .passwordHash("argon2id$dummy")
                        .status(UserStatus.ACTIVE)
                        .build());
    }

    private AppManager createAppManager() {
        return appManagerRepository.save(
                AppManager.builder()
                        .email("manager-" + UUID.randomUUID() + "@example.com")
                        .firstName("John")
                        .lastName("Doe")
                        .passwordHash("argon2id$dummy")
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }

    @Test
    @DisplayName("Refresh token cannot belong to both user and manager")
    void refreshTokenCannotBelongToBothUserAndManager() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);
        AppManager manager = createAppManager();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    refreshTokenRepository.saveAndFlush(
                            RefreshToken.builder()
                                    .familyId(UUID.randomUUID())
                                    .sessionStartedAt(Instant.now())
                                    .tokenHash("hash-" + UUID.randomUUID())
                                    .user(user)
                                    .appManager(manager)
                                    .app(app)
                                    .tenant(tenant)
                                    .client(client)
                                    .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                    .build());
                });
    }

    @Test
    @DisplayName("User refresh token cannot have null app, tenant, or client")
    void userRefreshTokenMustHaveAllContextFields() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);

        // Missing client
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    refreshTokenRepository.saveAndFlush(
                            RefreshToken.builder()
                                    .familyId(UUID.randomUUID())
                                    .sessionStartedAt(Instant.now())
                                    .tokenHash("hash-" + UUID.randomUUID())
                                    .user(user)
                                    .app(app)
                                    .tenant(tenant)
                                    .client(null)
                                    .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                    .build());
                });

        // Missing app
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    refreshTokenRepository.saveAndFlush(
                            RefreshToken.builder()
                                    .familyId(UUID.randomUUID())
                                    .sessionStartedAt(Instant.now())
                                    .tokenHash("hash-" + UUID.randomUUID())
                                    .user(user)
                                    .app(null)
                                    .tenant(tenant)
                                    .client(client)
                                    .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                    .build());
                });

        // Missing tenant
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    refreshTokenRepository.saveAndFlush(
                            RefreshToken.builder()
                                    .familyId(UUID.randomUUID())
                                    .sessionStartedAt(Instant.now())
                                    .tokenHash("hash-" + UUID.randomUUID())
                                    .user(user)
                                    .app(app)
                                    .tenant(null)
                                    .client(client)
                                    .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                    .build());
                });
    }

    @Test
    @DisplayName(
            "Bulk revocation revokes only active tokens in scope without overwriting already revoked reason")
    void bulkRevocationScopeAndReasonIntegrity() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user1 = createUser(app, tenant);
        User user2 = createUser(app, tenant);

        UUID family1 = UUID.randomUUID();
        UUID family2 = UUID.randomUUID();

        // Token 1: user1, active
        RefreshToken token1 =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.builder()
                                .familyId(family1)
                                .sessionStartedAt(Instant.now())
                                .tokenHash("hash-1-" + UUID.randomUUID())
                                .user(user1)
                                .app(app)
                                .tenant(tenant)
                                .client(client)
                                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                .build());

        // Token 2: user1, already revoked with REUSE_DETECTED
        RefreshToken token2 =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.builder()
                                .familyId(family1)
                                .sessionStartedAt(Instant.now())
                                .tokenHash("hash-2-" + UUID.randomUUID())
                                .user(user1)
                                .app(app)
                                .tenant(tenant)
                                .client(client)
                                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                .revokedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                                .revokedReason(RevocationReason.REUSE_DETECTED)
                                .build());

        // Token 3: user2, active
        RefreshToken token3 =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.builder()
                                .familyId(family2)
                                .sessionStartedAt(Instant.now())
                                .tokenHash("hash-3-" + UUID.randomUUID())
                                .user(user2)
                                .app(app)
                                .tenant(tenant)
                                .client(client)
                                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                .build());

        // Execute bulk revocation for user1 with PASSWORD_CHANGED
        transactionTemplate.execute(
                status -> {
                    int count =
                            refreshTokenRepository.revokeByUserId(
                                    user1.getId(),
                                    RevocationReason.PASSWORD_CHANGED,
                                    Instant.now());
                    assertEquals(1, count);
                    return null;
                });

        // Verify token1 is now revoked with PASSWORD_CHANGED
        RefreshToken reloaded1 = refreshTokenRepository.findById(token1.getId()).orElseThrow();
        assertNotNull(reloaded1.getRevokedAt());
        assertEquals(RevocationReason.PASSWORD_CHANGED, reloaded1.getRevokedReason());

        // Verify token2 retained REUSE_DETECTED reason
        RefreshToken reloaded2 = refreshTokenRepository.findById(token2.getId()).orElseThrow();
        assertEquals(RevocationReason.REUSE_DETECTED, reloaded2.getRevokedReason());

        // Verify token3 for user2 is still active
        RefreshToken reloaded3 = refreshTokenRepository.findById(token3.getId()).orElseThrow();
        assertNull(reloaded3.getRevokedAt());
        assertNull(reloaded3.getRevokedReason());
    }

    @Test
    @DisplayName("session_started_at column is NOT NULL")
    void sessionStartedAtCannotBeNull() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    refreshTokenRepository.saveAndFlush(
                            RefreshToken.builder()
                                    .familyId(UUID.randomUUID())
                                    .sessionStartedAt(null)
                                    .tokenHash("hash-" + UUID.randomUUID())
                                    .user(user)
                                    .app(app)
                                    .tenant(tenant)
                                    .client(client)
                                    .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                                    .build());
                });
    }
}
