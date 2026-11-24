package com.authvane.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.service.impl.AuditRetentionServiceImpl;
import com.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class AuditRetentionServiceTest {

    @Mock private AuditEventRepository auditEventRepository;

    @Mock private ScheduledJobLockService scheduledJobLock;

    private MutableClock clock;
    private AuthvaneProperties authvaneProperties;
    private AuditRetentionServiceImpl auditRetentionService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-11-19T04:15:00Z"));
        authvaneProperties = new AuthvaneProperties(); // default retention: 365 days
        auditRetentionService =
                new AuditRetentionServiceImpl(
                        auditEventRepository, scheduledJobLock, authvaneProperties, clock);
    }

    @Test
    @DisplayName("Should purge expired events when lock is acquired")
    void testPurgeExpiredEventsWhenLockAcquired() {
        when(scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.AUDIT_EVENT_RETENTION))
                .thenReturn(true);

        Instant expectedThreshold = clock.instant().minus(Duration.ofDays(365));
        List<UUID> sampleIds = List.of(UUID.randomUUID(), UUID.randomUUID());

        when(auditEventRepository.findIdsCreatedBefore(
                        eq(expectedThreshold), eq(PageRequest.of(0, 1000))))
                .thenReturn(sampleIds);
        when(auditEventRepository.deleteByIds(sampleIds)).thenReturn(2);

        int deleted = auditRetentionService.purgeExpiredEvents();

        assertEquals(2, deleted);
        verify(auditEventRepository)
                .findIdsCreatedBefore(eq(expectedThreshold), eq(PageRequest.of(0, 1000)));
        verify(auditEventRepository).deleteByIds(sampleIds);
    }

    @Test
    @DisplayName("Should return 0 and skip purge when lock cannot be acquired")
    void testPurgeExpiredEventsWhenLockNotAcquired() {
        when(scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.AUDIT_EVENT_RETENTION))
                .thenReturn(false);

        int deleted = auditRetentionService.purgeExpiredEvents();

        assertEquals(0, deleted);
        verifyNoInteractions(auditEventRepository);
    }
}
