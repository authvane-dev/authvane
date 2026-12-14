package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.MfaChallengePurpose;
import dev.authvane.core.model.MfaFactor;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.MfaChallengeService;
import dev.authvane.core.service.MfaFactorService;
import dev.authvane.core.service.MfaFirstFactorContext;
import dev.authvane.core.service.MfaOutcome;
import dev.authvane.core.service.MfaOwner;
import dev.authvane.core.service.MfaPolicyService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MfaPolicyServiceImpl implements MfaPolicyService {

    private final MfaFactorService mfaFactorService;
    private final MfaChallengeService mfaChallengeService;
    private final AppRepository appRepository;
    private final AuthvaneProperties properties;

    @Override
    public MfaOutcome evaluateAfterFirstFactor(MfaOwner owner, MfaFirstFactorContext context) {
        Optional<MfaFactor> activeFactor = mfaFactorService.findActiveFactor(owner);
        if (activeFactor.isPresent()) {
            MfaChallengeService.IssuedMfaChallenge challenge =
                    mfaChallengeService.create(owner, MfaChallengePurpose.VERIFY, context);
            return new MfaOutcome.MfaRequired(
                    challenge.rawToken(),
                    challenge.expiresInSeconds(),
                    activeFactor.get().getDigits());
        }

        MfaPolicy policy = resolvePolicy(owner, context);
        if (policy == MfaPolicy.REQUIRED) {
            MfaChallengeService.IssuedMfaChallenge challenge =
                    mfaChallengeService.create(owner, MfaChallengePurpose.ENROLL, context);
            return new MfaOutcome.EnrollmentRequired(
                    challenge.rawToken(),
                    challenge.expiresInSeconds(),
                    properties.getMfa().getTotp().getDigits());
        }

        return new MfaOutcome.IssueTokens();
    }

    @Override
    public ApiException toChallengeException(MfaOutcome outcome) {
        return switch (outcome) {
            case MfaOutcome.MfaRequired required ->
                    new ApiException(
                            ErrorCode.MFA_REQUIRED,
                            "Multi-factor authentication is required",
                            Map.of(
                                    "mfaToken", required.mfaToken(),
                                    "mfaTokenExpiresIn", required.expiresInSeconds(),
                                    "methods", List.of("totp", "recovery_code"),
                                    "digits", required.digits()));
            case MfaOutcome.EnrollmentRequired enrollment ->
                    new ApiException(
                            ErrorCode.MFA_ENROLLMENT_REQUIRED,
                            "Multi-factor authentication setup is required",
                            Map.of(
                                    "mfaToken", enrollment.mfaToken(),
                                    "mfaTokenExpiresIn", enrollment.expiresInSeconds(),
                                    "methods", List.of("totp"),
                                    "digits", enrollment.digits()));
            case MfaOutcome.IssueTokens ignored ->
                    throw new IllegalArgumentException(
                            "IssueTokens outcome does not map to a challenge exception");
        };
    }

    private MfaPolicy resolvePolicy(MfaOwner owner, MfaFirstFactorContext context) {
        return switch (owner) {
            case MfaOwner.AppManagerOwner ignored ->
                    MfaPolicy.valueOf(properties.getMfa().getPlatformPolicy());
            case MfaOwner.UserOwner(UUID appId, UUID userId) -> {
                if (context.app() != null && context.app().getMfaPolicy() != null) {
                    yield context.app().getMfaPolicy();
                }
                yield appRepository
                        .findById(appId)
                        .map(app -> app.getMfaPolicy())
                        .orElse(MfaPolicy.OPTIONAL);
            }
        };
    }
}
