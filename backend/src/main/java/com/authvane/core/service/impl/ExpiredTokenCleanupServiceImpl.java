package com.authvane.core.service.impl;

import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.service.ExpiredTokenCleanupService;
import com.authvane.core.service.ScheduledJob;
import com.authvane.core.service.ScheduledJobLockService;
import java.time.Clock;
import java.time.Duration;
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
    private final Clock clock;
    private final ScheduledJobLockService scheduledJobLock;

    private static final int BATCH_SIZE = 1000;
    private static final Duration RETENTION_PERIOD = Duration.ofDays(7);
    private static final Duration FEDERATED_ATTEMPT_RETENTION = Duration.ofHours(24);

    @Scheduled(cron = "${authvane.cleanup.cron:0 0 3 * * *}")
    @Transactional
    public void cleanupExpiredTokens() {
        if (!scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.EXPIRED_TOKEN_CLEANUP)) {
            log.info("Skipping expired tokens cleanup; another instance holds the lock");
            return;
        }
        Instant threshold = clock.instant().minus(RETENTION_PERIOD);
        log.info("Starting expired tokens cleanup job with threshold: {}", threshold);

        int totalRefreshTokensDeleted = cleanupExpiredRefreshTokens(threshold);
        int totalVerificationTokensDeleted = cleanupExpiredVerificationTokens(threshold);
        int totalFederatedAttemptsDeleted =
                federatedLoginAttemptRepository.deleteCreatedBefore(
                        clock.instant().minus(FEDERATED_ATTEMPT_RETENTION));

        log.info(
                "Expired tokens cleanup completed. Deleted {} refresh tokens, {} verification tokens, and {} federated login attempts",
                totalRefreshTokensDeleted,
                totalVerificationTokensDeleted,
                totalFederatedAttemptsDeleted);
    }

    public int cleanupExpiredRefreshTokens(Instant threshold) {
        int totalDeleted = 0;
        List<UUID> ids;
        do {
            ids =
                    refreshTokenRepository.findExpiredTokenIds(
                            threshold, PageRequest.of(0, BATCH_SIZE));
            if (!ids.isEmpty()) {
                totalDeleted += refreshTokenRepository.deleteByIds(ids);
            }
        } while (ids.size() == BATCH_SIZE);

        return totalDeleted;
    }

    public int cleanupExpiredVerificationTokens(Instant threshold) {
        int totalDeleted = 0;
        List<UUID> ids;
        do {
            ids =
                    verificationTokenRepository.findExpiredTokenIds(
                            threshold, PageRequest.of(0, BATCH_SIZE));
            if (!ids.isEmpty()) {
                totalDeleted += verificationTokenRepository.deleteByIds(ids);
            }
        } while (ids.size() == BATCH_SIZE);

        return totalDeleted;
    }
}
