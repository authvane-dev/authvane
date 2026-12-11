package com.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.repository.MfaRecoveryCodeRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.support.Base32;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@IntegrationTest
class MfaFactorServiceTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-12-11T10:00:00Z"));
        }
    }

    @Autowired private MutableClock clock;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MfaFactorRepository mfaFactorRepository;
    @Autowired private MfaRecoveryCodeRepository mfaRecoveryCodeRepository;
    @Autowired private AuditEventRepository auditEventRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.parse("2026-12-11T10:00:00Z"));
    }

    @Test
    void appManagerLifecycleSetupConfirmRegenerateAndDisable() {
        AppManager manager = createAppManager();
        MfaOwner owner = new MfaOwner.AppManagerOwner(manager.getId());

        // Policy OFF refuses setup
        assertThatThrownBy(() -> mfaFactorService.startSetup(owner, MfaPolicy.OFF))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.MFA_DISABLED);

        // First setup is replaced by a second setup
        MfaFactorService.MfaSetupResult firstSetup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        MfaFactorService.MfaSetupResult secondSetup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        assertThat(secondSetup.secret()).isNotEqualTo(firstSetup.secret());
        assertThat(secondSetup.otpauthUri()).contains("otpauth://totp/Authvane:");

        // Wrong code fails confirm
        assertThatThrownBy(() -> mfaFactorService.confirm(owner, "000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_MFA_CODE);

        // Valid code confirms and returns 10 recovery codes
        String validCode = currentCode(secondSetup);
        List<String> recoveryCodes = mfaFactorService.confirm(owner, validCode);
        assertThat(recoveryCodes).hasSize(10);

        // Status reflects active factor
        MfaFactorService.MfaStatus status = mfaFactorService.status(owner, MfaPolicy.OPTIONAL);
        assertThat(status.enabled()).isTrue();
        assertThat(status.method()).isEqualTo("TOTP");
        assertThat(status.recoveryCodesRemaining()).isEqualTo(10);

        // Second setup while active is refused
        assertThatThrownBy(() -> mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.MFA_ALREADY_ENABLED);

        // Same TOTP step cannot be reused
        assertThat(mfaFactorService.verifyTotp(owner, validCode)).isFalse();

        // Advance clock by 30s and regenerate recovery codes
        clock.advance(Duration.ofSeconds(30));
        String nextCode = currentCode(secondSetup);
        List<String> newCodes = mfaFactorService.regenerateRecoveryCodes(owner, nextCode);
        assertThat(newCodes).hasSize(10);

        // Old recovery code is no longer valid
        assertThat(mfaFactorService.verifyAndConsumeRecoveryCode(owner, recoveryCodes.get(0)))
                .isEmpty();

        // Disable refused under REQUIRED policy
        clock.advance(Duration.ofSeconds(30));
        String disableCode = currentCode(secondSetup);
        assertThatThrownBy(
                        () ->
                                mfaFactorService.disable(
                                        owner, MfaPolicy.REQUIRED, disableCode, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.MFA_REQUIRED_BY_POLICY);

        // Disable succeeds with a recovery code under OPTIONAL policy
        mfaFactorService.disable(owner, MfaPolicy.OPTIONAL, null, newCodes.get(0));
        assertThat(mfaFactorService.status(owner, MfaPolicy.OPTIONAL).enabled()).isFalse();

        List<AuditEvent> events = auditEventRepository.findAll();
        assertThat(events)
                .extracting(AuditEvent::getEventType)
                .contains(
                        AuditEventType.MFA_ENABLED.name(),
                        AuditEventType.MFA_RECOVERY_CODES_REGENERATED.name(),
                        AuditEventType.MFA_DISABLED.name());
    }

    @Test
    void expiredPendingFactorIsRejectedOnConfirm() {
        AppManager manager = createAppManager();
        MfaOwner owner = new MfaOwner.AppManagerOwner(manager.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);

        clock.advance(Duration.ofMinutes(16));
        String code = currentCode(setup);
        assertThatThrownBy(() -> mfaFactorService.confirm(owner, code))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_MFA_CODE);
    }

    @Test
    void resetDeletesActiveFactorAndNoOpsWhenAbsent() {
        User user = createUser();
        MfaOwner owner = new MfaOwner.UserOwner(user.getApp().getId(), user.getId());

        // Reset when no MFA is a no-op
        assertThat(mfaFactorService.reset(owner, "MANAGER_RESET")).isFalse();

        // Enable MFA and consume one recovery code
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        List<String> codes = mfaFactorService.confirm(owner, currentCode(setup));
        OptionalInt remaining = mfaFactorService.verifyAndConsumeRecoveryCode(owner, codes.get(0));
        assertThat(remaining).hasValue(9);
        assertThat(mfaFactorService.verifyAndConsumeRecoveryCode(owner, codes.get(0))).isEmpty();

        // Reset removes factor and recovery codes
        assertThat(mfaFactorService.reset(owner, "MANAGER_RESET")).isTrue();
        assertThat(mfaFactorService.hasActiveFactor(owner)).isFalse();
        assertThat(
                        mfaFactorRepository.findByUserIdAndStatus(
                                user.getId(), com.authvane.core.model.MfaFactorStatus.ACTIVE))
                .isEmpty();
    }

    private String currentCode(MfaFactorService.MfaSetupResult setup) {
        TotpParameters params =
                new TotpParameters(
                        setup.algorithm(), setup.digits(), Duration.ofSeconds(setup.period()));
        long step = clock.instant().getEpochSecond() / setup.period();
        return totpService.generate(params, Base32.decode(setup.secret()), step);
    }

    private AppManager createAppManager() {
        return appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email("mfa-svc-" + UUID.randomUUID() + "@example.com")
                        .firstName("MFA")
                        .lastName("Tester")
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }

    private User createUser() {
        App app =
                appRepository.saveAndFlush(
                        App.builder()
                                .slug("mfa-svc-app-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("MFA Service App")
                                .status(AppStatus.ACTIVE)
                                .build());
        Tenant tenant =
                tenantRepository.saveAndFlush(
                        Tenant.builder()
                                .app(app)
                                .slug("mfa-svc-t-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("MFA Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());
        return userRepository.saveAndFlush(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("mfa-user-" + UUID.randomUUID() + "@example.com")
                        .status(UserStatus.ACTIVE)
                        .build());
    }
}
