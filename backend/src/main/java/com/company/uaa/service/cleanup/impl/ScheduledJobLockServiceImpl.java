package com.company.uaa.service.cleanup.impl;

import com.company.uaa.service.cleanup.ScheduledJob;
import com.company.uaa.service.cleanup.ScheduledJobLockService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ScheduledJobLockServiceImpl implements ScheduledJobLockService {

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryAcquireForCurrentTransaction(ScheduledJob job) {
        Boolean acquired =
                jdbcTemplate.queryForObject(
                        "SELECT pg_try_advisory_xact_lock(?)", Boolean.class, job.getLockKey());
        return Boolean.TRUE.equals(acquired);
    }
}
