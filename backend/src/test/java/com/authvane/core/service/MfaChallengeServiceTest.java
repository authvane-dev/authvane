package com.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.MfaChallenge;
import com.authvane.core.model.MfaChallengePurpose;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.MfaChallengeRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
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
class MfaChallengeServiceTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
        }
    }

    @Autowired private MutableClock clock;
    @Autowired private MfaChallengeService challengeService;
    @Autowired private MfaChallengeRepository challengeRepository;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.parse("2026-12-11T10:00:00Z"));
    }

    @Test
    void platformChallengeStoresHashOnlyAndEnforcesExpiryPurposeConsumptionAndMaxAttempts() {
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("ch-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Ch")
                                .lastName("Mgr")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        MfaChallengeService.IssuedMfaChallenge issued =
                challengeService.create(
                        new MfaOwner.AppManagerOwner(manager.getId()),
                        MfaChallengePurpose.VERIFY,
                        MfaFirstFactorContext.platformPassword());

        // Raw token is never stored in DB
        MfaChallenge stored = challengeRepository.findById(issued.challengeId()).orElseThrow();
        assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(issued.rawToken());

        // Valid lookup succeeds
        assertThat(
                        challengeService.requireValidPlatformChallenge(
                                issued.rawToken(), MfaChallengePurpose.VERIFY))
                .isNotNull();

        // Wrong purpose rejected
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidPlatformChallenge(
                                        issued.rawToken(), MfaChallengePurpose.ENROLL))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);

        // 5 failed attempts consume the challenge
        for (int i = 0; i < 5; i++) {
            challengeService.recordFailedAttemptInNewTransaction(issued.challengeId());
        }
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidPlatformChallenge(
                                        issued.rawToken(), MfaChallengePurpose.VERIFY))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);

        // Expiry rejects challenge
        MfaChallengeService.IssuedMfaChallenge expiring =
                challengeService.create(
                        new MfaOwner.AppManagerOwner(manager.getId()),
                        MfaChallengePurpose.VERIFY,
                        MfaFirstFactorContext.platformPassword());
        clock.advance(Duration.ofMinutes(6));
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidPlatformChallenge(
                                        expiring.rawToken(), MfaChallengePurpose.VERIFY))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);
    }

    @Test
    void appChallengeEnforcesAppAndClientMatch() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("ch-owner-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("One")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app1 = appProvisioningService.createApp(manager.getId(), "App1", "ch-app1-" + suffix);
        App app2 = appProvisioningService.createApp(manager.getId(), "App2", "ch-app2-" + suffix);
        Tenant tenant1 =
                tenantProvisioningService.createTenant(
                        app1.getId(), "ch-t1-" + suffix, "Tenant 1", false);
        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app1)
                                .tenant(tenant1)
                                .email("ch-user-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        Client clientA =
                clientRepository
                        .findByAppIdAndClientId(app1.getId(), "console_" + app1.getSlug())
                        .orElseThrow();
        Client clientB =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(app1)
                                .clientId("other_" + suffix)
                                .name("Other Client")
                                .clientType(ClientType.PUBLIC)
                                .build());

        MfaChallengeService.IssuedMfaChallenge issued =
                challengeService.create(
                        new MfaOwner.UserOwner(app1.getId(), user.getId()),
                        MfaChallengePurpose.VERIFY,
                        MfaFirstFactorContext.appPassword(app1, clientA));

        // Same app & client succeeds
        assertThat(
                        challengeService.requireValidAppChallenge(
                                issued.rawToken(),
                                app1.getId(),
                                clientA.getId(),
                                MfaChallengePurpose.VERIFY))
                .isNotNull();

        // Different client rejected
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidAppChallenge(
                                        issued.rawToken(),
                                        app1.getId(),
                                        clientB.getId(),
                                        MfaChallengePurpose.VERIFY))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);

        // Different app rejected
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidAppChallenge(
                                        issued.rawToken(),
                                        app2.getId(),
                                        clientA.getId(),
                                        MfaChallengePurpose.VERIFY))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);

        // Consumed challenge rejected
        challengeService.consumeInNewTransaction(issued.challengeId());
        assertThatThrownBy(
                        () ->
                                challengeService.requireValidAppChallenge(
                                        issued.rawToken(),
                                        app1.getId(),
                                        clientA.getId(),
                                        MfaChallengePurpose.VERIFY))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GRANT);
    }
}
