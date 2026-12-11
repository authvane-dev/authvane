package com.authvane.core.service;

import com.authvane.core.controller.ApiException;

/** Evaluates MFA policy after a valid first factor and builds challenge Problem Details errors. */
public interface MfaPolicyService {

    MfaOutcome evaluateAfterFirstFactor(MfaOwner owner, MfaFirstFactorContext context);

    ApiException toChallengeException(MfaOutcome outcome);
}
