package com.company.uaa.service.cleanup;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.company.uaa.repository.RefreshTokenRepository;
import com.company.uaa.repository.VerificationTokenRepository;
import com.company.uaa.service.cleanup.impl.ExpiredTokenCleanupServiceImpl;
import com.company.uaa.support.MutableClock;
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

        cleanupJob.cleanupExpiredTokens();

        verify(refreshTokenRepository).deleteByIds(mockRefreshIds);
        verify(verificationTokenRepository).deleteByIds(mockVerificationIds);
    }

    @Test
    @DisplayName("Cleanup is skipped when lock is held elsewhere")
    void cleanupIsSkippedWhenLockIsHeldElsewhere() {
        when(scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.EXPIRED_TOKEN_CLEANUP))
                .thenReturn(false);

        cleanupJob.cleanupExpiredTokens();

        verifyNoInteractions(refreshTokenRepository);
        verifyNoInteractions(verificationTokenRepository);
    }
}
