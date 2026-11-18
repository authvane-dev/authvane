package com.company.uaa.service.cleanup.impl;

import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.repository.VerificationTokenRepository;
import com.company.uaa.service.cleanup.ExpiredTokenCleanupService;
import com.company.uaa.service.cleanup.ScheduledJob;
import com.company.uaa.service.cleanup.ScheduledJobLockService;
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
    private final Clock clock;
    private final ScheduledJobLockService scheduledJobLock;

    private static final int BATCH_SIZE = 1000;
    private static final Duration RETENTION_PERIOD = Duration.ofDays(7);

    @Scheduled(cron = "${uaa.cleanup.cron:0 0 3 * * *}")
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

        log.info(
                "Expired tokens cleanup completed. Deleted {} refresh tokens and {} verification tokens",
                totalRefreshTokensDeleted,
                totalVerificationTokensDeleted);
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
