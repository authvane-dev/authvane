package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@IntegrationTest
class RefreshTokenScopeTest {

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
    @Autowired private MfaChallengeRepository mfaChallengeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private SecureTokenService secureTokenService;
    @Autowired private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.parse("2026-01-01T00:00:00Z"));
    }

    private record TestContext(App app, Tenant tenant, Client client, User user) {}

    private TestContext setupContext() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("oidc-rt-app-" + UUID.randomUUID())
                                .name("OIDC RT App")
                                .status(AppStatus.ACTIVE)
                                .build());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("oidc-rt-tenant-" + UUID.randomUUID())
                                .name("OIDC RT Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("oidc-client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("OIDC RT Client")
                                .status(ClientStatus.ACTIVE)
                                .build());

        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("oidc-user-" + UUID.randomUUID() + "@example.com")
                                .passwordHash("argon2id$dummy")
                                .status(UserStatus.ACTIVE)
                                .build());

        return new TestContext(app, tenant, client, user);
    }

    @Test
    void scopeAndSessionStartedAtArePreservedAcrossMultipleRotations() {
        TestContext ctx = setupContext();
        Instant initialTime = clock.instant();
        String expectedScope = "openid email profile";

        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(),
                        ctx.app.getId(),
                        ctx.tenant.getId(),
                        ctx.client.getId(),
                        null,
                        expectedScope);

        String token0 = refreshTokenService.startSession(subject);
        RefreshToken entity0 =
                refreshTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(token0))
                        .orElseThrow();
        assertThat(entity0.getScope()).isEqualTo(expectedScope);

        clock.advance(Duration.ofMinutes(10));
        RotationResult rot1 =
                refreshTokenService.rotate(token0, ctx.client.getClientId(), ctx.app.getId());
        assertThat(rot1.scope()).isEqualTo(expectedScope);
        assertThat(rot1.sessionStartedAt()).isEqualTo(entity0.getSessionStartedAt());
        assertThat(((SessionSubject.UserSession) rot1.subject()).scope()).isEqualTo(expectedScope);

        clock.advance(Duration.ofHours(2));
        RotationResult rot2 =
                refreshTokenService.rotate(
                        rot1.rawRefreshToken(), ctx.client.getClientId(), ctx.app.getId());
        assertThat(rot2.scope()).isEqualTo(expectedScope);
        assertThat(rot2.sessionStartedAt()).isEqualTo(entity0.getSessionStartedAt());
        assertThat(rot2.sessionStartedAt())
                .isEqualTo(initialTime.truncatedTo(java.time.temporal.ChronoUnit.MICROS));

        RefreshToken entity2 =
                refreshTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rot2.rawRefreshToken()))
                        .orElseThrow();
        assertThat(entity2.getScope()).isEqualTo(expectedScope);
        assertThat(entity2.getSessionStartedAt()).isEqualTo(entity0.getSessionStartedAt());
    }

    @Test
    void sessionWithoutScopePreservesNullScopeAcrossRotations() {
        TestContext ctx = setupContext();
        SessionSubject.UserSession subject =
                new SessionSubject.UserSession(
                        ctx.user.getId(), ctx.app.getId(), ctx.tenant.getId(), ctx.client.getId());

        String token0 = refreshTokenService.startSession(subject);
        clock.advance(Duration.ofMinutes(5));

        RotationResult rot1 =
                refreshTokenService.rotate(token0, ctx.client.getClientId(), ctx.app.getId());
        assertThat(rot1.scope()).isNull();
        assertThat(((SessionSubject.UserSession) rot1.subject()).scope()).isNull();

        RefreshToken entity1 =
                refreshTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rot1.rawRefreshToken()))
                        .orElseThrow();
        assertThat(entity1.getScope()).isNull();
    }

    @Test
    void mfaChallengePersistsScopeAndNonceColumns() {
        TestContext ctx = setupContext();
        String tokenHash = secureTokenService.sha256Hex("challenge-" + UUID.randomUUID());

        MfaChallenge saved =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash(tokenHash)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .user(ctx.user)
                                .app(ctx.app)
                                .client(ctx.client)
                                .loginMethod("PASSWORD")
                                .scope("openid email")
                                .nonce("test-nonce-123")
                                .expiresAt(clock.instant().plus(Duration.ofMinutes(5)))
                                .createdAt(clock.instant())
                                .build());

        MfaChallenge loaded = mfaChallengeRepository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getScope()).isEqualTo("openid email");
        assertThat(loaded.getNonce()).isEqualTo("test-nonce-123");
    }
}
