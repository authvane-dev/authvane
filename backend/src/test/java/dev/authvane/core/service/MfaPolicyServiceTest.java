package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.support.Base32;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@IntegrationTest
class MfaPolicyServiceTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
        }
    }

    @Autowired private MutableClock clock;
    @Autowired private MfaPolicyService policyService;
    @Autowired private MfaFactorService factorService;
    @Autowired private TotpService totpService;
    @Autowired private AuthvaneProperties properties;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private AppRepository appRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;

    private String originalPlatformPolicy;

    @BeforeEach
    void setUp() {
        originalPlatformPolicy = properties.getMfa().getPlatformPolicy();
        clock.setInstant(Instant.parse("2026-12-11T10:00:00Z"));
    }

    @AfterEach
    void tearDown() {
        properties.getMfa().setPlatformPolicy(originalPlatformPolicy);
    }

    @Test
    void platformPolicyMatrixForNonePendingAndActiveFactors() {
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("pol-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Pol")
                                .lastName("Mgr")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        MfaOwner owner = new MfaOwner.AppManagerOwner(manager.getId());
        MfaFirstFactorContext ctx = MfaFirstFactorContext.platformPassword();

        // No factor: OFF -> IssueTokens, OPTIONAL -> IssueTokens, REQUIRED -> EnrollmentRequired
        properties.getMfa().setPlatformPolicy("OFF");
        assertThat(policyService.evaluateAfterFirstFactor(owner, ctx))
                .isInstanceOf(MfaOutcome.IssueTokens.class);

        properties.getMfa().setPlatformPolicy("OPTIONAL");
        assertThat(policyService.evaluateAfterFirstFactor(owner, ctx))
                .isInstanceOf(MfaOutcome.IssueTokens.class);

        properties.getMfa().setPlatformPolicy("REQUIRED");
        MfaOutcome enroll = policyService.evaluateAfterFirstFactor(owner, ctx);
        assertThat(enroll).isInstanceOf(MfaOutcome.EnrollmentRequired.class);
        ApiException enrollEx = policyService.toChallengeException(enroll);
        assertThat(enrollEx.getErrorCode()).isEqualTo(ErrorCode.MFA_ENROLLMENT_REQUIRED);
        assertThat(enrollEx.getProperties().get("methods")).isEqualTo(List.of("totp"));
        assertThat(enrollEx.getProperties().get("mfaToken")).isNotNull();
        assertThat(enrollEx.getProperties().get("mfaTokenExpiresIn")).isEqualTo(900L);

        // Pending factor (not confirmed) behaves like no active factor
        MfaFactorService.MfaSetupResult setup = factorService.startSetup(owner, MfaPolicy.OPTIONAL);
        properties.getMfa().setPlatformPolicy("OPTIONAL");
        assertThat(policyService.evaluateAfterFirstFactor(owner, ctx))
                .isInstanceOf(MfaOutcome.IssueTokens.class);

        // Confirm factor -> Active factor requires MFA under all policies including OFF
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        factorService.confirm(
                owner, totpService.generate(params, Base32.decode(setup.secret()), step));

        for (String policy : List.of("OFF", "OPTIONAL", "REQUIRED")) {
            properties.getMfa().setPlatformPolicy(policy);
            MfaOutcome verify = policyService.evaluateAfterFirstFactor(owner, ctx);
            assertThat(verify).isInstanceOf(MfaOutcome.MfaRequired.class);
            ApiException verifyEx = policyService.toChallengeException(verify);
            assertThat(verifyEx.getErrorCode()).isEqualTo(ErrorCode.MFA_REQUIRED);
            assertThat(verifyEx.getProperties().get("methods"))
                    .isEqualTo(List.of("totp", "recovery_code"));
            assertThat(verifyEx.getProperties().get("mfaTokenExpiresIn")).isEqualTo(300L);
        }
    }

    @Test
    void appPolicyMatrixRespectsAppsMfaPolicyColumn() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("pol-owner-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("Two")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "Pol App", "pol-app-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "pol-t-" + suffix, "Pol Tenant", false);
        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("pol-user-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), user.getId());

        app.setMfaPolicy(MfaPolicy.OPTIONAL);
        appRepository.saveAndFlush(app);
        assertThat(
                        policyService.evaluateAfterFirstFactor(
                                owner, MfaFirstFactorContext.appPassword(app, consoleClient)))
                .isInstanceOf(MfaOutcome.IssueTokens.class);

        app.setMfaPolicy(MfaPolicy.REQUIRED);
        appRepository.saveAndFlush(app);
        assertThat(
                        policyService.evaluateAfterFirstFactor(
                                owner, MfaFirstFactorContext.appPassword(app, consoleClient)))
                .isInstanceOf(MfaOutcome.EnrollmentRequired.class);

        // Active factor still requires MFA even when app policy becomes OFF
        MfaFactorService.MfaSetupResult setup = factorService.startSetup(owner, MfaPolicy.REQUIRED);
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        factorService.confirm(
                owner, totpService.generate(params, Base32.decode(setup.secret()), step));

        app.setMfaPolicy(MfaPolicy.OFF);
        appRepository.saveAndFlush(app);
        assertThat(
                        policyService.evaluateAfterFirstFactor(
                                owner, MfaFirstFactorContext.appPassword(app, consoleClient)))
                .isInstanceOf(MfaOutcome.MfaRequired.class);
    }
}
