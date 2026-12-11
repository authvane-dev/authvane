package com.authvane.core.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.MailThrottleEventRepository;
import com.authvane.core.repository.MfaChallengeRepository;
import com.authvane.core.repository.MfaFactorRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.service.impl.ExpiredTokenCleanupServiceImpl;
import com.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class ExpiredTokenCleanupJobTest {

    @Mock private RefreshTokenRepository refreshTokenRepository;

    @Mock private VerificationTokenRepository verificationTokenRepository;

    @Mock private FederatedLoginAttemptRepository federatedLoginAttemptRepository;

    @Mock private MailThrottleEventRepository mailThrottleEventRepository;

    @Mock private MfaChallengeRepository mfaChallengeRepository;

    @Mock private MfaFactorRepository mfaFactorRepository;

    @Mock private ScheduledJobLockService scheduledJobLock;

    private MutableClock clock;
    private ExpiredTokenCleanupService cleanupJob;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-11-16T10:00:00Z"));
        cleanupJob =
                new ExpiredTokenCleanupServiceImpl(
                        refreshTokenRepository,
                        verificationTokenRepository,
                        federatedLoginAttemptRepository,
                        mailThrottleEventRepository,
                        mfaChallengeRepository,
                        mfaFactorRepository,
                        new AuthvaneProperties(),
                        clock,
                        scheduledJobLock);
    }

    @Test
    @DisplayName("Cleanup should delete expired tokens with 7-day retention threshold")
    void testCleanupExpiredTokens() {
        when(scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.EXPIRED_TOKEN_CLEANUP))
                .thenReturn(true);
        Instant expectedThreshold = clock.instant().minus(Duration.ofDays(7));
        List<UUID> mockRefreshIds = List.of(UUID.randomUUID(), UUID.randomUUID());
        List<UUID> mockVerificationIds = List.of(UUID.randomUUID());

        when(refreshTokenRepository.findExpiredTokenIds(eq(expectedThreshold), any(Pageable.class)))
                .thenReturn(mockRefreshIds)
                .thenReturn(Collections.emptyList());
        when(refreshTokenRepository.deleteByIds(mockRefreshIds)).thenReturn(2);

        when(verificationTokenRepository.findExpiredTokenIds(
                        eq(expectedThreshold), any(Pageable.class)))
                .thenReturn(mockVerificationIds)
                .thenReturn(Collections.emptyList());
        when(verificationTokenRepository.deleteByIds(mockVerificationIds)).thenReturn(1);
        when(federatedLoginAttemptRepository.deleteCreatedBefore(any())).thenReturn(3);

        cleanupJob.cleanupExpiredTokens();

        verify(refreshTokenRepository).deleteByIds(mockRefreshIds);
        verify(verificationTokenRepository).deleteByIds(mockVerificationIds);
        verify(federatedLoginAttemptRepository)
                .deleteCreatedBefore(clock.instant().minus(Duration.ofHours(24)));
        verify(mailThrottleEventRepository)
                .deleteCreatedBefore(clock.instant().minus(Duration.ofHours(24)));
        verify(mfaChallengeRepository)
                .deleteExpiredOrConsumedBatch(clock.instant().minus(Duration.ofHours(24)), 1000);
        verify(mfaFactorRepository)
                .deleteExpiredPendingBatch(
                        clock.instant().minus(Duration.ofHours(24)).minus(Duration.ofMinutes(15)),
                        1000);
    }

    @Test
    @DisplayName("Cleanup is skipped when lock is held elsewhere")
    void cleanupIsSkippedWhenLockIsHeldElsewhere() {
        when(scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.EXPIRED_TOKEN_CLEANUP))
                .thenReturn(false);

        cleanupJob.cleanupExpiredTokens();

        verifyNoInteractions(refreshTokenRepository);
        verifyNoInteractions(verificationTokenRepository);
        verifyNoInteractions(federatedLoginAttemptRepository);
        verifyNoInteractions(mfaChallengeRepository);
        verifyNoInteractions(mfaFactorRepository);
    }
}
