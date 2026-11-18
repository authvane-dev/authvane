package com.company.uaa.service;

public interface ScheduledJobLockService {
    boolean tryAcquireForCurrentTransaction(ScheduledJob job);
}
