package dev.authvane.core.service;

public interface ScheduledJobLockService {
    boolean tryAcquireForCurrentTransaction(ScheduledJob job);
}
