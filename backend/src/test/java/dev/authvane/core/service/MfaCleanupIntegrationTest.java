package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.MfaChallenge;
import dev.authvane.core.model.MfaChallengePurpose;
import dev.authvane.core.model.MfaFactor;
import dev.authvane.core.model.MfaFactorStatus;
import dev.authvane.core.model.MfaFactorType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.MfaChallengeRepository;
import dev.authvane.core.repository.MfaFactorRepository;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@IntegrationTest
class MfaCleanupIntegrationTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired private ExpiredTokenCleanupService cleanupService;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private MfaChallengeRepository mfaChallengeRepository;
    @Autowired private MfaFactorRepository mfaFactorRepository;
    @Autowired private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void cleanupRemovesOldChallengesAndPendingFactorsWhileKeepingRecentAndActiveRows() {
        Instant now = clock.instant();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        AppManager mgr1 = saveManager("clean-1-" + suffix + "@example.com");
        AppManager mgr2 = saveManager("clean-2-" + suffix + "@example.com");
        AppManager mgr3 = saveManager("clean-3-" + suffix + "@example.com");

        // Challenges: old expired, old consumed, recent expired, active
        MfaChallenge oldExpired =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash("old-exp-" + suffix)
                                .appManager(mgr1)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .loginMethod("PASSWORD")
                                .expiresAt(now.minus(Duration.ofHours(25)))
                                .createdAt(now.minus(Duration.ofHours(26)))
                                .build());
        MfaChallenge oldConsumed =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash("old-cons-" + suffix)
                                .appManager(mgr1)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .loginMethod("PASSWORD")
                                .expiresAt(now.minus(Duration.ofHours(20)))
                                .consumedAt(now.minus(Duration.ofHours(25)))
                                .createdAt(now.minus(Duration.ofHours(26)))
                                .build());
        MfaChallenge recentExpired =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash("recent-exp-" + suffix)
                                .appManager(mgr1)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .loginMethod("PASSWORD")
                                .expiresAt(now.minus(Duration.ofHours(1)))
                                .createdAt(now.minus(Duration.ofHours(2)))
                                .build());
        MfaChallenge activeChallenge =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash("active-" + suffix)
                                .appManager(mgr1)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .loginMethod("PASSWORD")
                                .expiresAt(now.plus(Duration.ofMinutes(5)))
                                .createdAt(now)
                                .build());

        // Factors: old PENDING, recent PENDING, old ACTIVE
        MfaFactor oldPending =
                mfaFactorRepository.saveAndFlush(
                        MfaFactor.builder()
                                .appManager(mgr1)
                                .type(MfaFactorType.TOTP)
                                .status(MfaFactorStatus.PENDING)
                                .secretEncrypted("enc-1")
                                .algorithm("SHA1")
                                .digits((short) 6)
                                .periodSeconds((short) 30)
                                .createdAt(now.minus(Duration.ofHours(26)))
                                .build());
        MfaFactor recentPending =
                mfaFactorRepository.saveAndFlush(
                        MfaFactor.builder()
                                .appManager(mgr2)
                                .type(MfaFactorType.TOTP)
                                .status(MfaFactorStatus.PENDING)
                                .secretEncrypted("enc-2")
                                .algorithm("SHA1")
                                .digits((short) 6)
                                .periodSeconds((short) 30)
                                .createdAt(now.minus(Duration.ofHours(1)))
                                .build());
        MfaFactor oldActive =
                mfaFactorRepository.saveAndFlush(
                        MfaFactor.builder()
                                .appManager(mgr3)
                                .type(MfaFactorType.TOTP)
                                .status(MfaFactorStatus.ACTIVE)
                                .secretEncrypted("enc-3")
                                .algorithm("SHA1")
                                .digits((short) 6)
                                .periodSeconds((short) 30)
                                .confirmedAt(now.minus(Duration.ofDays(30)))
                                .createdAt(now.minus(Duration.ofDays(30)))
                                .build());

        cleanupService.cleanupExpiredTokens();

        assertThat(mfaChallengeRepository.findById(oldExpired.getId())).isEmpty();
        assertThat(mfaChallengeRepository.findById(oldConsumed.getId())).isEmpty();
        assertThat(mfaChallengeRepository.findById(recentExpired.getId())).isPresent();
        assertThat(mfaChallengeRepository.findById(activeChallenge.getId())).isPresent();

        assertThat(mfaFactorRepository.findById(oldPending.getId())).isEmpty();
        assertThat(mfaFactorRepository.findById(recentPending.getId())).isPresent();
        assertThat(mfaFactorRepository.findById(oldActive.getId())).isPresent();
    }

    private AppManager saveManager(String email) {
        return appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email(email)
                        .firstName("Clean")
                        .lastName("Tester")
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }
}
