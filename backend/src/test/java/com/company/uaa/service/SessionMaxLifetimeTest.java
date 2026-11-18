package com.company.uaa.service.token;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.cleanup.ExpiredTokenCleanupService;
import com.company.uaa.support.IntegrationTest;
import com.company.uaa.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class SessionMaxLifetimeTest {

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        }
    }

    @Autowired private RefreshTokenService refreshTokenService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ExpiredTokenCleanupService expiredTokenCleanupService;
    @Autowired private MutableClock clock;
    @Autowired private TransactionTemplate transactionTemplate;

    private App app;
    private Tenant tenant;
    private Client client;
    private User user;

    @BeforeEach
    void setUp() {
        clock.setInstant(Instant.parse("2026-01-01T00:00:00Z"));

        app =
                appRepository.save(
                        App.builder()
                                .slug("session-app-" + UUID.randomUUID())
                                .name("Session App")
                                .status(AppStatus.ACTIVE)
                                .build());

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("session-tenant-" + UUID.randomUUID())
                                .name("Session Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Session Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("argon2id$dummy")
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Absolute lifetime survives cleanup of expired rows")
    void absoluteLifetimeSurvivesCleanup() {
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        user.getId(), app.getId(), tenant.getId(), client.getId());

        Instant sessionStart = clock.instant();
        String currentToken = refreshTokenService.startSession(subject);
        RotationResult lastResult = null;

        // Rotate 6 times every 13 days
        for (int i = 0; i < 6; i++) {
            clock.advance(Duration.ofDays(13));
            String tokenToRotate = currentToken;
            lastResult =
                    transactionTemplate.execute(
                            status ->
                                    refreshTokenService.rotate(
                                            tokenToRotate, client.getClientId(), app.getId()));
            assertNotNull(lastResult);
            currentToken = lastResult.rawRefreshToken();

            // Run cleanup after rotation
            transactionTemplate.execute(
                    status -> {
                        expiredTokenCleanupService.cleanupExpiredTokens();
                        return null;
                    });
        }

        // 6th rotation is at 6 * 13 = 78 days.
        // Its expiresAt must equal sessionStart + 90 days.
        Instant maxExpectedDeadline = sessionStart.plus(Duration.ofDays(90));
        assertEquals(maxExpectedDeadline, lastResult.expiresAt());

        // Advance 13 more days (day 91)
        clock.advance(Duration.ofDays(13));
        String finalToken = currentToken;
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                transactionTemplate.execute(
                                        status ->
                                                refreshTokenService.rotate(
                                                        finalToken,
                                                        client.getClientId(),
                                                        app.getId())));
        assertEquals(ErrorCode.INVALID_GRANT, ex.getErrorCode());

        // Verify cleanup deleted earlier expired rows in this family
        UUID familyId =
                refreshTokenRepository.findAll().stream()
                        .filter(
                                t ->
                                        t.getUser() != null
                                                && t.getUser().getId().equals(user.getId()))
                        .map(RefreshToken::getFamilyId)
                        .findFirst()
                        .orElseThrow();

        long familyRowCount =
                refreshTokenRepository.findAll().stream()
                        .filter(t -> familyId.equals(t.getFamilyId()))
                        .count();

        assertTrue(
                familyRowCount < 7,
                "Expected family row count ("
                        + familyRowCount
                        + ") to be less than 7 due to cleanup");
    }

    @Test
    @DisplayName("Rotation near limit caps expiry at session start plus 90 days")
    void rotationNearLimitCapsExpiry() {
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        user.getId(), app.getId(), tenant.getId(), client.getId());

        Instant sessionStart = clock.instant();
        String currentToken = refreshTokenService.startSession(subject);

        // Advance 8 times every 10 days (up to 80 days), then 5 days to 85 days
        for (int i = 0; i < 8; i++) {
            clock.advance(Duration.ofDays(10));
            String tokenToRotate = currentToken;
            RotationResult rot =
                    transactionTemplate.execute(
                            status ->
                                    refreshTokenService.rotate(
                                            tokenToRotate, client.getClientId(), app.getId()));
            assertNotNull(rot);
            currentToken = rot.rawRefreshToken();
        }

        // Advance 5 days to day 85
        clock.advance(Duration.ofDays(5));
        String tokenAt85 = currentToken;

        RotationResult result =
                transactionTemplate.execute(
                        status ->
                                refreshTokenService.rotate(
                                        tokenAt85, client.getClientId(), app.getId()));

        assertNotNull(result);
        Instant expectedDeadline = sessionStart.plus(Duration.ofDays(90));
        assertEquals(expectedDeadline, result.expiresAt());
    }
}
