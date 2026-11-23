package com.company.brehon.service;

public interface ScheduledJobLockService {
    boolean tryAcquireForCurrentTransaction(ScheduledJob job);
}
