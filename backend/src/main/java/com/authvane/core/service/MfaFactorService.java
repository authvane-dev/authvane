package com.authvane.core.service;

import com.authvane.core.model.MfaFactor;
import com.authvane.core.model.MfaPolicy;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/** Manages TOTP factor enrollment, confirmation, verification, recovery codes, and resets. */
public interface MfaFactorService {

    record MfaStatus(
            boolean enabled, String method, int recoveryCodesRemaining, MfaPolicy policy) {}

    record MfaSetupResult(
            String secret, String otpauthUri, String algorithm, int digits, int period) {}

    MfaStatus status(MfaOwner owner, MfaPolicy policy);

    MfaSetupResult startSetup(MfaOwner owner, MfaPolicy policy);

    List<String> confirm(MfaOwner owner, String code);

    List<String> regenerateRecoveryCodes(MfaOwner owner, String code);

    void disable(MfaOwner owner, MfaPolicy policy, String code, String recoveryCode);

    /**
     * Resets MFA for the owner without requiring a code.
     *
     * @return {@code true} if an active factor existed and was removed, {@code false} otherwise
     */
    boolean reset(MfaOwner owner, String reason);

    boolean hasActiveFactor(MfaOwner owner);

    Optional<MfaFactor> findActiveFactor(MfaOwner owner);

    boolean verifyTotp(MfaOwner owner, String code);

    /**
     * Verifies and marks a recovery code as used.
     *
     * @return the number of remaining unused recovery codes, or empty if no code matched
     */
    OptionalInt verifyAndConsumeRecoveryCode(MfaOwner owner, String rawRecoveryCode);
}
