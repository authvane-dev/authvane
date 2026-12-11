package com.authvane.core.service;

/** Decision returned after a valid first factor (password or federated sign-in). */
public sealed interface MfaOutcome
        permits MfaOutcome.IssueTokens, MfaOutcome.MfaRequired, MfaOutcome.EnrollmentRequired {

    record IssueTokens() implements MfaOutcome {}

    record MfaRequired(String mfaToken, long expiresInSeconds, int digits) implements MfaOutcome {}

    record EnrollmentRequired(String mfaToken, long expiresInSeconds, int digits)
            implements MfaOutcome {}
}
