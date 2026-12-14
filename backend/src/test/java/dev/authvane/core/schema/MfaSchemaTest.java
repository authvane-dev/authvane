package dev.authvane.core.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.MfaChallenge;
import dev.authvane.core.model.MfaChallengePurpose;
import dev.authvane.core.model.MfaFactor;
import dev.authvane.core.model.MfaFactorStatus;
import dev.authvane.core.model.MfaFactorType;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.model.MfaRecoveryCode;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.TenantStatus;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.MfaChallengeRepository;
import dev.authvane.core.repository.MfaFactorRepository;
import dev.authvane.core.repository.MfaRecoveryCodeRepository;
import dev.authvane.core.repository.TenantRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.support.IntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class MfaSchemaTest {

    @Autowired private AppRepository appRepository;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MfaFactorRepository mfaFactorRepository;
    @Autowired private MfaRecoveryCodeRepository mfaRecoveryCodeRepository;
    @Autowired private MfaChallengeRepository mfaChallengeRepository;

    @Test
    @DisplayName("New App defaults to OPTIONAL mfa_policy")
    void appDefaultsToOptionalMfaPolicy() {
        App app =
                appRepository.saveAndFlush(
                        App.builder()
                                .slug("mfa-default-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("MFA Default App")
                                .status(AppStatus.ACTIVE)
                                .build());

        assertEquals(MfaPolicy.OPTIONAL, app.getMfaPolicy());
    }

    @Test
    @DisplayName("mfa_factors enforces single owner and partial unique active/pending constraints")
    void mfaFactorConstraints() {
        AppManager manager = createAppManager();
        User user = createUser();

        // Neither owner set
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor().status(MfaFactorStatus.PENDING).build()));

        // Both owners set
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor()
                                        .appManager(manager)
                                        .user(user)
                                        .status(MfaFactorStatus.PENDING)
                                        .build()));

        // One ACTIVE and one PENDING for same manager are allowed, but not a second of either
        MfaFactor activeManagerFactor =
                mfaFactorRepository.saveAndFlush(
                        baseFactor()
                                .appManager(manager)
                                .status(MfaFactorStatus.ACTIVE)
                                .confirmedAt(Instant.now())
                                .build());
        assertNotNull(activeManagerFactor.getId());

        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor()
                                        .appManager(manager)
                                        .status(MfaFactorStatus.ACTIVE)
                                        .build()));

        MfaFactor pendingManagerFactor =
                mfaFactorRepository.saveAndFlush(
                        baseFactor().appManager(manager).status(MfaFactorStatus.PENDING).build());
        assertNotNull(pendingManagerFactor.getId());

        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor()
                                        .appManager(manager)
                                        .status(MfaFactorStatus.PENDING)
                                        .build()));

        // Same partial unique constraints for user
        MfaFactor activeUserFactor =
                mfaFactorRepository.saveAndFlush(
                        baseFactor()
                                .user(user)
                                .status(MfaFactorStatus.ACTIVE)
                                .confirmedAt(Instant.now())
                                .build());
        assertNotNull(activeUserFactor.getId());

        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor().user(user).status(MfaFactorStatus.ACTIVE).build()));

        mfaFactorRepository.saveAndFlush(
                baseFactor().user(user).status(MfaFactorStatus.PENDING).build());

        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaFactorRepository.saveAndFlush(
                                baseFactor().user(user).status(MfaFactorStatus.PENDING).build()));

        // Recovery codes link to factor and persist 64-char hash
        MfaRecoveryCode code =
                mfaRecoveryCodeRepository.saveAndFlush(
                        MfaRecoveryCode.builder()
                                .factor(activeUserFactor)
                                .codeHash("a".repeat(64))
                                .build());
        assertNotNull(code.getId());
        assertEquals(
                1L,
                mfaRecoveryCodeRepository.countByFactorIdAndUsedAtIsNull(activeUserFactor.getId()));
    }

    @Test
    @DisplayName("mfa_challenges enforces single owner and unique token_hash")
    void mfaChallengeConstraints() {
        AppManager manager = createAppManager();
        User user = createUser();
        Instant now = Instant.now();

        // No owner
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaChallengeRepository.saveAndFlush(
                                MfaChallenge.builder()
                                        .tokenHash("1".repeat(64))
                                        .purpose(MfaChallengePurpose.VERIFY)
                                        .loginMethod("PASSWORD")
                                        .expiresAt(now.plusSeconds(300))
                                        .build()));

        // Two owners
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaChallengeRepository.saveAndFlush(
                                MfaChallenge.builder()
                                        .tokenHash("2".repeat(64))
                                        .purpose(MfaChallengePurpose.VERIFY)
                                        .appManager(manager)
                                        .user(user)
                                        .loginMethod("PASSWORD")
                                        .expiresAt(now.plusSeconds(300))
                                        .build()));

        // Valid challenge
        String hash = "3".repeat(64);
        MfaChallenge saved =
                mfaChallengeRepository.saveAndFlush(
                        MfaChallenge.builder()
                                .tokenHash(hash)
                                .purpose(MfaChallengePurpose.VERIFY)
                                .appManager(manager)
                                .loginMethod("PASSWORD")
                                .expiresAt(now.plusSeconds(300))
                                .build());
        assertNotNull(saved.getId());

        // Duplicate token hash
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        mfaChallengeRepository.saveAndFlush(
                                MfaChallenge.builder()
                                        .tokenHash(hash)
                                        .purpose(MfaChallengePurpose.ENROLL)
                                        .appManager(manager)
                                        .loginMethod("PASSWORD")
                                        .expiresAt(now.plusSeconds(300))
                                        .build()));
    }

    private MfaFactor.MfaFactorBuilder baseFactor() {
        return MfaFactor.builder()
                .type(MfaFactorType.TOTP)
                .secretEncrypted("encrypted-secret")
                .algorithm("SHA1")
                .digits((short) 6)
                .periodSeconds((short) 30);
    }

    private AppManager createAppManager() {
        return appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email("mfa-mgr-" + UUID.randomUUID() + "@example.com")
                        .firstName("MFA")
                        .lastName("Manager")
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }

    private User createUser() {
        App app =
                appRepository.saveAndFlush(
                        App.builder()
                                .slug("mfa-app-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("MFA App")
                                .status(AppStatus.ACTIVE)
                                .build());
        Tenant tenant =
                tenantRepository.saveAndFlush(
                        Tenant.builder()
                                .app(app)
                                .slug("mfa-tenant-" + UUID.randomUUID().toString().substring(0, 8))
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
