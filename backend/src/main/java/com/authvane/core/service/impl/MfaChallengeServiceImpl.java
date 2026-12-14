package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.MfaChallenge;
import com.authvane.core.model.MfaChallengePurpose;
import com.authvane.core.model.User;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.MfaChallengeRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.MfaChallengeService;
import com.authvane.core.service.MfaFirstFactorContext;
import com.authvane.core.service.MfaOwner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MfaChallengeServiceImpl implements MfaChallengeService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String INVALID_MFA_TOKEN_DETAIL = "Invalid or expired MFA token";

    private final MfaChallengeRepository mfaChallengeRepository;
    private final AppManagerRepository appManagerRepository;
    private final UserRepository userRepository;
    private final AuthvaneProperties properties;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IssuedMfaChallenge create(
            MfaOwner owner, MfaChallengePurpose purpose, MfaFirstFactorContext context) {
        byte[] rawBytes = new byte[32];
        SECURE_RANDOM.nextBytes(rawBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
        String tokenHash = sha256Hex(rawToken);

        Duration ttl =
                purpose == MfaChallengePurpose.ENROLL
                        ? properties.getMfa().getEnrollmentTtl()
                        : properties.getMfa().getChallengeTtl();
        Instant now = clock.instant();

        MfaChallenge.MfaChallengeBuilder builder =
                MfaChallenge.builder()
                        .tokenHash(tokenHash)
                        .purpose(purpose)
                        .app(context.app())
                        .client(context.client())
                        .identityProvider(context.identityProvider())
                        .federatedLoginAttempt(context.federatedLoginAttempt())
                        .loginMethod(context.loginMethod())
                        .scope(context.scope())
                        .nonce(context.nonce())
                        .attempts(0)
                        .expiresAt(now.plus(ttl))
                        .createdAt(now);

        if (owner instanceof MfaOwner.AppManagerOwner(UUID appManagerId)) {
            AppManager manager = appManagerRepository.getReferenceById(appManagerId);
            builder.appManager(manager);
        } else {
            MfaOwner.UserOwner userOwner = (MfaOwner.UserOwner) owner;
            User user = userRepository.getReferenceById(userOwner.userId());
            builder.user(user);
        }

        MfaChallenge saved = mfaChallengeRepository.saveAndFlush(builder.build());
        return new IssuedMfaChallenge(saved.getId(), rawToken, ttl.toSeconds());
    }

    @Override
    @Transactional(readOnly = true)
    public MfaChallenge requireValidPlatformChallenge(
            String rawToken, MfaChallengePurpose expectedPurpose) {
        MfaChallenge challenge = loadActiveChallenge(rawToken, expectedPurpose);
        if (challenge.getAppManager() == null) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL);
        }
        return challenge;
    }

    @Override
    @Transactional(readOnly = true)
    public MfaChallenge requireValidAppChallenge(
            String rawToken, UUID appId, UUID clientId, MfaChallengePurpose expectedPurpose) {
        MfaChallenge challenge = loadActiveChallenge(rawToken, expectedPurpose);
        if (challenge.getUser() == null
                || challenge.getApp() == null
                || !challenge.getApp().getId().equals(appId)
                || challenge.getClient() == null
                || !challenge.getClient().getId().equals(clientId)) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL);
        }
        return challenge;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedAttemptInNewTransaction(UUID challengeId) {
        mfaChallengeRepository
                .findById(challengeId)
                .ifPresent(
                        challenge -> {
                            int attempts = challenge.getAttempts() + 1;
                            challenge.setAttempts(attempts);
                            if (attempts >= properties.getMfa().getChallengeMaxAttempts()
                                    && challenge.getConsumedAt() == null) {
                                challenge.setConsumedAt(clock.instant());
                            }
                            mfaChallengeRepository.saveAndFlush(challenge);
                        });
    }

    @Override
    @Transactional
    public void consume(UUID challengeId) {
        markConsumed(challengeId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void consumeInNewTransaction(UUID challengeId) {
        markConsumed(challengeId);
    }

    @Override
    @Transactional
    public void consumeByFederatedLoginAttempt(UUID federatedLoginAttemptId) {
        List<MfaChallenge> openChallenges =
                mfaChallengeRepository.findByFederatedLoginAttemptIdAndConsumedAtIsNull(
                        federatedLoginAttemptId);
        if (openChallenges.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        for (MfaChallenge challenge : openChallenges) {
            challenge.setConsumedAt(now);
        }
        mfaChallengeRepository.saveAllAndFlush(openChallenges);
    }

    private void markConsumed(UUID challengeId) {
        mfaChallengeRepository
                .findById(challengeId)
                .ifPresent(
                        challenge -> {
                            if (challenge.getConsumedAt() == null) {
                                challenge.setConsumedAt(clock.instant());
                                mfaChallengeRepository.saveAndFlush(challenge);
                            }
                        });
    }

    private MfaChallenge loadActiveChallenge(String rawToken, MfaChallengePurpose expectedPurpose) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL);
        }
        MfaChallenge challenge =
                mfaChallengeRepository
                        .findByTokenHash(sha256Hex(rawToken))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL));

        if (challenge.getConsumedAt() != null
                || !challenge.getExpiresAt().isAfter(clock.instant())) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL);
        }
        if (expectedPurpose != null && challenge.getPurpose() != expectedPurpose) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_MFA_TOKEN_DETAIL);
        }
        return challenge;
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
