package dev.authvane.core.service;

import java.util.OptionalLong;

/** RFC 6238 Time-based One-Time Password (TOTP) generation and verification. */
public interface TotpService {

    /** Generates a cryptographically random secret sized for the given parameters. */
    byte[] generateSecret(TotpParameters params);

    /** Generates a zero-padded TOTP code for the given secret and time step. */
    String generate(TotpParameters params, byte[] secret, long step);

    /**
     * Verifies a user-supplied TOTP code against the current clock within the drift window.
     *
     * @param lastUsedStep last accepted step, or {@code null} if never used
     * @return the accepted time step if valid and strictly greater than {@code lastUsedStep}
     */
    OptionalLong verify(
            TotpParameters params, byte[] secret, String code, Long lastUsedStep, int driftSteps);

    /** Builds a standard {@code otpauth://totp/...} URI for authenticator apps. */
    String otpauthUri(
            String issuer, String accountName, String base32Secret, TotpParameters params);
}
