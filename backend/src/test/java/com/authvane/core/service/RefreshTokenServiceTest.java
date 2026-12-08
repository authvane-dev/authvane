package com.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.*;
import com.authvane.core.repository.*;
import com.authvane.core.service.impl.RefreshTokenServiceImpl;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class RefreshTokenServiceTest {

    @Autowired private RefreshTokenService refreshTokenService;

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private IdentityProviderRepository identityProviderRepository;

    @Autowired private AuditEventRepository auditEventRepository;

    @Autowired private SessionStateCheckerService sessionStateChecker;

    @Autowired private AuditEventService auditEventService;

    @Autowired private SecureTokenService secureTokenGenerator;

    @Autowired private AuthvaneProperties authvaneProperties;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    private record TestContext(App app, Tenant tenant, Client client, User user) {}

    private TestContext setupContext() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("rt-app-" + UUID.randomUUID())
                                .name("RT App")
                                .status(AppStatus.ACTIVE)
                                .build());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("rt-tenant-" + UUID.randomUUID())
                                .name("RT Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("RT Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("argon2id$dummy")
                                .status(UserStatus.ACTIVE)
                                .build());

        return new TestContext(app, tenant, client, user);
    }

    @Test
    @DisplayName("Rotation generates a new token and marks the previous token as used")
    void testRotationGeneratesNewAndMarksOldUsed() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        String initialToken = refreshTokenService.startSession(subject);
        assertNotNull(initialToken);

        RotationResult result =
                refreshTokenService.rotate(initialToken, ctx.client.getClientId(), ctx.app.getId());
        assertNotNull(result.rawRefreshToken());
        assertNotEquals(initialToken, result.rawRefreshToken());

        // Initial token should now have used_at populated
        String initialHash = secureTokenGenerator.sha256Hex(initialToken);
        RefreshToken initialEntity =
                refreshTokenRepository.findByTokenHash(initialHash).orElseThrow();
        assertNotNull(initialEntity.getUsedAt());
        assertNull(initialEntity.getRevokedAt());

        // New token should be active (used_at and revoked_at null)
        String newHash = secureTokenGenerator.sha256Hex(result.rawRefreshToken());
        RefreshToken newEntity = refreshTokenRepository.findByTokenHash(newHash).orElseThrow();
        assertNull(newEntity.getUsedAt());
        assertNull(newEntity.getRevokedAt());
        assertEquals(initialEntity.getFamilyId(), newEntity.getFamilyId());
    }

    @Test
    @DisplayName(
            "Presenting an already used token revokes all tokens in family with REUSE_DETECTED and writes audit event")
    void testReuseDetectionRevokesFamily() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        String token1 = refreshTokenService.startSession(subject);
        RotationResult rot1 =
                refreshTokenService.rotate(token1, ctx.client.getClientId(), ctx.app.getId());
        String token2 = rot1.rawRefreshToken();

        // Presenting token1 again (reuse!)
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    token1, ctx.client.getClientId(), ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());

        // Both token1 and token2 in the family must now be revoked with REUSE_DETECTED
        String hash1 = secureTokenGenerator.sha256Hex(token1);
        String hash2 = secureTokenGenerator.sha256Hex(token2);

        RefreshToken entity1 = refreshTokenRepository.findByTokenHash(hash1).orElseThrow();
        RefreshToken entity2 = refreshTokenRepository.findByTokenHash(hash2).orElseThrow();

        assertEquals(RevocationReason.REUSE_DETECTED, entity1.getRevokedReason());
        assertEquals(RevocationReason.REUSE_DETECTED, entity2.getRevokedReason());

        // Audit event must be recorded
        List<AuditEvent> events =
                auditEventRepository.findByAppIdOrderByCreatedAtDesc(ctx.app.getId());
        boolean hasReuseAudit =
                events.stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.REFRESH_TOKEN_REUSE_DETECTED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && "REUSE_DETECTED"
                                                        .equals(e.getDetails().get("reason")));
        assertTrue(
                hasReuseAudit,
                "Expected REFRESH_TOKEN_REUSE_DETECTED audit event with REUSE_DETECTED reason");
    }

    @Test
    @DisplayName(
            "Concurrent rotation requests with the same token: only one succeeds, the other fails")
    void testConcurrentRotationWithSameToken() throws Exception {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        String rawToken = refreshTokenService.startSession(subject);

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CyclicBarrier barrier = new CyclicBarrier(threads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        List<Callable<Void>> tasks =
                List.of(
                        () -> {
                            barrier.await();
                            try {
                                refreshTokenService.rotate(
                                        rawToken, ctx.client.getClientId(), ctx.app.getId());
                                successCount.incrementAndGet();
                            } catch (Exception e) {
                                failureCount.incrementAndGet();
                            }
                            return null;
                        },
                        () -> {
                            barrier.await();
                            try {
                                refreshTokenService.rotate(
                                        rawToken, ctx.client.getClientId(), ctx.app.getId());
                                successCount.incrementAndGet();
                            } catch (Exception e) {
                                failureCount.incrementAndGet();
                            }
                            return null;
                        });

        executor.invokeAll(tasks);
        executor.shutdown();
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));

        assertEquals(1, successCount.get(), "Exactly one concurrent rotation request must succeed");
        assertEquals(1, failureCount.get(), "The duplicate request must fail");
    }

    @Test
    @DisplayName("Token expiry cannot exceed 90-day maximum session lifetime")
    void testMaxSessionLifetimeCapping() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        MutableClock mutableClock = new MutableClock(Instant.now());
        RefreshTokenService serviceWithClock =
                new RefreshTokenServiceImpl(
                        refreshTokenRepository,
                        userRepository,
                        appRepository,
                        tenantRepository,
                        clientRepository,
                        identityProviderRepository,
                        appManagerRepository,
                        secureTokenGenerator,
                        sessionStateChecker,
                        auditEventService,
                        authvaneProperties,
                        mutableClock);

        String currentToken = serviceWithClock.startSession(subject);

        // Chain rotations every 10 days up to day 80 (since each token TTL is 14 days)
        for (int day = 10; day <= 80; day += 10) {
            mutableClock.advance(Duration.ofDays(10));
            final String tokenToRotate = currentToken;
            RotationResult stepRot =
                    transactionTemplate.execute(
                            status ->
                                    serviceWithClock.rotate(
                                            tokenToRotate,
                                            ctx.client.getClientId(),
                                            ctx.app.getId()));
            currentToken = stepRot.rawRefreshToken();
        }

        // Advance 5 more days to day 85
        mutableClock.advance(Duration.ofDays(5));
        final String tokenAt85 = currentToken;
        RotationResult rotResult =
                transactionTemplate.execute(
                        status ->
                                serviceWithClock.rotate(
                                        tokenAt85, ctx.client.getClientId(), ctx.app.getId()));

        Instant sessionStart =
                refreshTokenRepository
                        .findByTokenHash(secureTokenGenerator.sha256Hex(tokenAt85))
                        .get()
                        .getSessionStartedAt();

        Instant maxExpectedDeadline = sessionStart.plus(Duration.ofDays(90));
        assertEquals(maxExpectedDeadline, rotResult.expiresAt());

        // Advance past day 90 -> rotation should fail with max session lifetime exceeded
        mutableClock.advance(Duration.ofDays(6));
        assertThrows(
                ApiException.class,
                () -> {
                    transactionTemplate.execute(
                            status ->
                                    serviceWithClock.rotate(
                                            rotResult.rawRefreshToken(),
                                            ctx.client.getClientId(),
                                            ctx.app.getId()));
                });
    }

    @Test
    @DisplayName(
            "Disabled user/tenant/app/client causes rotation to fail and session to be revoked")
    void testDisabledEntityRevokesSession() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        // 1. User DISABLED
        String token = refreshTokenService.startSession(subject);
        ctx.user.setStatus(UserStatus.DISABLED);
        userRepository.saveAndFlush(ctx.user);

        ApiException exUser =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    token, ctx.client.getClientId(), ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, exUser.getErrorCode());

        String hash = secureTokenGenerator.sha256Hex(token);
        RefreshToken entity = refreshTokenRepository.findByTokenHash(hash).orElseThrow();
        assertEquals(RevocationReason.ACCOUNT_DISABLED, entity.getRevokedReason());

        // Restore user for next check
        ctx.user.setStatus(UserStatus.ACTIVE);
        userRepository.saveAndFlush(ctx.user);

        // 2. Tenant INACTIVE
        String tokenTenant = refreshTokenService.startSession(subject);
        ctx.tenant.setStatus(TenantStatus.INACTIVE);
        tenantRepository.saveAndFlush(ctx.tenant);

        ApiException exTenant =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    tokenTenant, ctx.client.getClientId(), ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, exTenant.getErrorCode());
        RefreshToken entityTenant =
                refreshTokenRepository
                        .findByTokenHash(secureTokenGenerator.sha256Hex(tokenTenant))
                        .orElseThrow();
        assertEquals(RevocationReason.TENANT_DISABLED, entityTenant.getRevokedReason());

        // Restore tenant
        ctx.tenant.setStatus(TenantStatus.ACTIVE);
        tenantRepository.saveAndFlush(ctx.tenant);

        // 3. App DISABLED
        String tokenApp = refreshTokenService.startSession(subject);
        ctx.app.setStatus(AppStatus.DISABLED);
        appRepository.saveAndFlush(ctx.app);

        ApiException exApp =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    tokenApp, ctx.client.getClientId(), ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, exApp.getErrorCode());
        RefreshToken entityApp =
                refreshTokenRepository
                        .findByTokenHash(secureTokenGenerator.sha256Hex(tokenApp))
                        .orElseThrow();
        assertEquals(RevocationReason.APP_DISABLED, entityApp.getRevokedReason());

        // Restore app
        ctx.app.setStatus(AppStatus.ACTIVE);
        appRepository.saveAndFlush(ctx.app);

        // 4. Client INACTIVE
        String tokenClient = refreshTokenService.startSession(subject);
        ctx.client.setStatus(ClientStatus.INACTIVE);
        clientRepository.saveAndFlush(ctx.client);

        ApiException exClient =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    tokenClient, ctx.client.getClientId(), ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, exClient.getErrorCode());
        RefreshToken entityClient =
                refreshTokenRepository
                        .findByTokenHash(secureTokenGenerator.sha256Hex(tokenClient))
                        .orElseThrow();
        assertEquals(RevocationReason.CLIENT_DISABLED, entityClient.getRevokedReason());
    }

    @Test
    @DisplayName("Rotation with mismatched client ID fails")
    void testClientMismatchFails() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        String rawToken = refreshTokenService.startSession(subject);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> {
                            refreshTokenService.rotate(
                                    rawToken, "wrong-client-id", ctx.app.getId());
                        });
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());
    }

    @Test
    @DisplayName("Rotating with token of another app does not consume token")
    void rotateWithTokenOfAnotherAppDoesNotConsumeToken() {
        TestContext ctxA = setupContext();
        TestContext ctxB = setupContext();

        SessionSubject.UserSession subjectA =
                new SessionSubject.UserSession(
                        ctxA.user.getId(),
                        ctxA.app.getId(),
                        ctxA.tenant.getId(),
                        ctxA.client.getId());
        String tokenA = refreshTokenService.startSession(subjectA);

        // Attempt rotation with App B's expectedAppId
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                refreshTokenService.rotate(
                                        tokenA, ctxB.client.getClientId(), ctxB.app.getId()));
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());

        // Token should not be consumed; successful rotation with App A
        RotationResult successResult =
                refreshTokenService.rotate(tokenA, ctxA.client.getClientId(), ctxA.app.getId());
        assertNotNull(successResult);
        assertNotNull(successResult.rawRefreshToken());
    }

    @Test
    @DisplayName("Rotating user session without clientId fails and does not consume token")
    void rotateUserSessionWithoutClientIdFails() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());
        String token = refreshTokenService.startSession(subject);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> refreshTokenService.rotate(token, null, ctx.app.getId()));
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());

        String hash = secureTokenGenerator.sha256Hex(token);
        RefreshToken entity = refreshTokenRepository.findByTokenHash(hash).orElseThrow();
        assertNull(entity.getUsedAt());
    }

    @Test
    @DisplayName("Platform scope rejects user token")
    void platformScopeRejectsUserToken() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());
        String token = refreshTokenService.startSession(subject);

        ApiException ex =
                assertThrows(
                        ApiException.class, () -> refreshTokenService.rotate(token, null, null));
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());
    }

    @Test
    @DisplayName("Rotation preserves identityProviderId across rotated refresh tokens")
    void rotationPreservesIdentityProviderId() {
        TestContext ctx = setupContext();
        IdentityProvider provider =
                identityProviderRepository.saveAndFlush(
                        IdentityProvider.builder()
                                .app(ctx.app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.GOOGLE)
                                .issuer("https://accounts.google.com")
                                .authorizationEndpoint(
                                        "https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                                .clientId("google-client-id")
                                .clientSecretEncrypted("enc-secret")
                                .enabled(true)
                                .build());

        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(),
                        ctx.app.getId(),
                        ctx.tenant.getId(),
                        ctx.client.getId(),
                        provider.getId());

        String initialToken = refreshTokenService.startSession(subject);
        RefreshToken initialEntity =
                refreshTokenRepository
                        .findByTokenHash(secureTokenGenerator.sha256Hex(initialToken))
                        .orElseThrow();
        assertNotNull(initialEntity.getIdentityProvider());
        assertEquals(provider.getId(), initialEntity.getIdentityProvider().getId());

        RotationResult rotated =
                refreshTokenService.rotate(initialToken, ctx.client.getClientId(), ctx.app.getId());
        SessionSubject.UserSession rotatedSubject =
                assertInstanceOf(SessionSubject.UserSession.class, rotated.subject());
        assertEquals(provider.getId(), rotatedSubject.identityProviderId());

        RefreshToken rotatedEntity =
                refreshTokenRepository
                        .findByTokenHash(
                                secureTokenGenerator.sha256Hex(rotated.rawRefreshToken()))
                        .orElseThrow();
        assertNotNull(rotatedEntity.getIdentityProvider());
        assertEquals(provider.getId(), rotatedEntity.getIdentityProvider().getId());
    }
}
