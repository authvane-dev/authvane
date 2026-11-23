package com.company.brehon.service.impl;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.repository.AuditEventRepository;
import com.company.brehon.service.AuditRetentionService;
import com.company.brehon.service.ScheduledJob;
import com.company.brehon.service.ScheduledJobLockService;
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
public class AuditRetentionServiceImpl implements AuditRetentionService {

    private static final int BATCH_SIZE = 1000;

    private final AuditEventRepository auditEventRepository;
    private final ScheduledJobLockService scheduledJobLock;
    private final BrehonProperties brehonProperties;
    private final Clock clock;

    @Scheduled(cron = "${brehon.cleanup.audit-retention-cron:0 15 4 * * *}")
    @Transactional
    public int purgeExpiredEvents() {
        if (!scheduledJobLock.tryAcquireForCurrentTransaction(ScheduledJob.AUDIT_EVENT_RETENTION)) {
            log.info("Skipping audit event retention; another instance holds the lock");
            return 0;
        }
        Instant threshold = clock.instant().minus(brehonProperties.getAudit().getRetention());
        int totalDeleted = 0;
        List<UUID> ids;
        do {
            ids =
                    auditEventRepository.findIdsCreatedBefore(
                            threshold, PageRequest.of(0, BATCH_SIZE));
            if (!ids.isEmpty()) {
                totalDeleted += auditEventRepository.deleteByIds(ids);
            }
        } while (ids.size() == BATCH_SIZE);
        log.info("Audit event retention deleted {} events older than {}", totalDeleted, threshold);
        return totalDeleted;
    }
}
