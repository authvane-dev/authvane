package com.company.uaa.service.cleanup;

public interface ScheduledJobLockService {
    boolean tryAcquireForCurrentTransaction(ScheduledJob job);
}
