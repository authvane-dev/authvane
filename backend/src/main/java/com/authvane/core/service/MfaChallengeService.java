package com.authvane.core.service;

import com.authvane.core.model.MfaChallenge;
import com.authvane.core.model.MfaChallengePurpose;
import java.util.UUID;

/** Issues, validates, tracks failed attempts for, and consumes short-lived MFA challenges. */
public interface MfaChallengeService {

    record IssuedMfaChallenge(UUID challengeId, String rawToken, long expiresInSeconds) {}

    IssuedMfaChallenge create(
            MfaOwner owner, MfaChallengePurpose purpose, MfaFirstFactorContext context);

    /**
     * Loads and validates a platform MFA challenge.
     *
     * @param expectedPurpose if non-null, requires the challenge to have this exact purpose
     */
    MfaChallenge requireValidPlatformChallenge(
            String rawToken, MfaChallengePurpose expectedPurpose);

    /**
     * Loads and validates an app MFA challenge, verifying app and client match.
     *
     * @param expectedPurpose if non-null, requires the challenge to have this exact purpose
     */
    MfaChallenge requireValidAppChallenge(
            String rawToken, UUID appId, UUID clientId, MfaChallengePurpose expectedPurpose);

    /** Increments failed attempts in a new transaction, consuming the challenge at max attempts. */
    void recordFailedAttemptInNewTransaction(UUID challengeId);

    /** Marks the challenge as consumed in the current transaction. */
    void consume(UUID challengeId);

    /** Marks the challenge as consumed in a new transaction (safe when throwing an exception). */
    void consumeInNewTransaction(UUID challengeId);

    /** Consumes any open MFA challenges linked to the given federated login attempt. */
    void consumeByFederatedLoginAttempt(UUID federatedLoginAttemptId);
}
