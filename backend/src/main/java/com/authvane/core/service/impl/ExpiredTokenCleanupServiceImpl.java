package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.MailThrottleEventRepository;
import com.authvane.core.repository.MfaChallengeRepository;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.service.ExpiredTokenCleanupService;
import com.authvane.core.service.ScheduledJob;
import com.authvane.core.service.ScheduledJobLockService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExpiredTokenCleanupServiceImpl implements ExpiredTokenCleanupService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final FederatedLoginAttemptRepository federatedLoginAttemptRepository;
    private final MailThrottleEventRepository mailThrottleEventRepository;
    private final MfaChallengeRepository mfaChallengeRepository;
    private final MfaFactorRepository mfaFactorRepository;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;
    private final ScheduledJobLockService scheduledJobLock;

    @Scheduled(cron = "${authvane.cleanup.cron:0 0 3 * * *}")
    @Transactional
    public void cleanupExpiredTokens() {
        if (!scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.EXPIRED_TOKEN_CLEANUP)) {
            log.info("Skipping expired tokens cleanup; another instance holds the lock");
            return;
        }
        AuthvaneProperties.Cleanup cleanup = authvaneProperties.getCleanup();
        Instant threshold = clock.instant().minus(cleanup.getExpiredTokenRetention());
        log.info("Starting expired tokens cleanup job with threshold: {}", threshold);

        int totalRefreshTokensDeleted = cleanupExpiredRefreshTokens(threshold);
        int totalVerificationTokensDeleted = cleanupExpiredVerificationTokens(threshold);
        int totalFederatedAttemptsDeleted =
                federatedLoginAttemptRepository.deleteCreatedBefore(
                        clock.instant().minus(cleanup.getFederatedAttemptRetention()));
        int totalMailThrottleEventsDeleted =
                mailThrottleEventRepository.deleteCreatedBefore(
                        clock.instant()
                                .minus(
                                        authvaneProperties
                                                .getSecurity()
                                                .getMailThrottle()
                                                .getRetention()));
        Instant mfaChallengeCutoff = clock.instant().minus(cleanup.getMfaChallengeRetention());
        int totalMfaChallengesDeleted = cleanupExpiredMfaChallenges(mfaChallengeCutoff);
        Instant pendingFactorCutoff =
                mfaChallengeCutoff.minus(authvaneProperties.getMfa().getEnrollmentTtl());
        int totalPendingMfaFactorsDeleted = cleanupExpiredPendingMfaFactors(pendingFactorCutoff);

        log.info(
                "Expired tokens cleanup completed. Deleted {} refresh tokens, {} verification tokens, {} federated login attempts, {} mail throttle events, {} MFA challenges, and {} pending MFA factors",
                totalRefreshTokensDeleted,
                totalVerificationTokensDeleted,
                totalFederatedAttemptsDeleted,
                totalMailThrottleEventsDeleted,
                totalMfaChallengesDeleted,
                totalPendingMfaFactorsDeleted);
    }

    public int cleanupExpiredRefreshTokens(Instant threshold) {
        int batchSize = authvaneProperties.getCleanup().getBatchSize();
        int totalDeleted = 0;
        List<UUID> ids;
        do {
            ids =
                    refreshTokenRepository.findExpiredTokenIds(
                            threshold, PageRequest.of(0, batchSize));
            if (!ids.isEmpty()) {
                totalDeleted += refreshTokenRepository.deleteByIds(ids);
            }
        } while (ids.size() == batchSize);

        return totalDeleted;
    }

    public int cleanupExpiredVerificationTokens(Instant threshold) {
        int batchSize = authvaneProperties.getCleanup().getBatchSize();
        int totalDeleted = 0;
        List<UUID> ids;
        do {
            ids =
                    verificationTokenRepository.findExpiredTokenIds(
                            threshold, PageRequest.of(0, batchSize));
            if (!ids.isEmpty()) {
                totalDeleted += verificationTokenRepository.deleteByIds(ids);
            }
        } while (ids.size() == batchSize);

        return totalDeleted;
    }

    public int cleanupExpiredMfaChallenges(Instant cutoff) {
        int batchSize = authvaneProperties.getCleanup().getBatchSize();
        int totalDeleted = 0;
        int deleted;
        do {
            deleted = mfaChallengeRepository.deleteExpiredOrConsumedBatch(cutoff, batchSize);
            totalDeleted += deleted;
        } while (deleted == batchSize);

        return totalDeleted;
    }

    public int cleanupExpiredPendingMfaFactors(Instant cutoff) {
        int batchSize = authvaneProperties.getCleanup().getBatchSize();
        int totalDeleted = 0;
        int deleted;
        do {
            deleted = mfaFactorRepository.deleteExpiredPendingBatch(cutoff, batchSize);
            totalDeleted += deleted;
        } while (deleted == batchSize);

        return totalDeleted;
    }
}
