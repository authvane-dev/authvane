package com.company.uaa.service.cleanup;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class ScheduledJobLockTest {

    @Autowired private ScheduledJobLockService scheduledJobLockService;

    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("1. Advisory lock is exclusive across concurrent transactions")
    void lockIsExclusiveAcrossTransactions() {
        TransactionTemplate tx1 = new TransactionTemplate(transactionManager);
        TransactionTemplate tx2 = new TransactionTemplate(transactionManager);
        tx2.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx1.execute(
                status1 -> {
                    boolean acquired1 =
                            scheduledJobLockService.tryAcquireForCurrentTransaction(
                                    ScheduledJob.EXPIRED_TOKEN_CLEANUP);
                    assertTrue(acquired1, "Outer transaction should acquire advisory lock");

                    Boolean acquired2 =
                            tx2.execute(
                                    status2 ->
                                            scheduledJobLockService.tryAcquireForCurrentTransaction(
                                                    ScheduledJob.EXPIRED_TOKEN_CLEANUP));
                    assertFalse(
                            Boolean.TRUE.equals(acquired2),
                            "Concurrent transaction should not acquire the same lock");

                    return null;
                });
    }

    @Test
    @DisplayName("2. Advisory lock is released after transaction commits")
    void lockIsReleasedAfterCommit() {
        TransactionTemplate tx1 = new TransactionTemplate(transactionManager);
        TransactionTemplate tx2 = new TransactionTemplate(transactionManager);

        tx1.execute(
                status -> {
                    boolean acquired =
                            scheduledJobLockService.tryAcquireForCurrentTransaction(
                                    ScheduledJob.EXPIRED_TOKEN_CLEANUP);
                    assertTrue(acquired);
                    return null;
                });

        Boolean acquiredAfterCommit =
                tx2.execute(
                        status ->
                                scheduledJobLockService.tryAcquireForCurrentTransaction(
                                        ScheduledJob.EXPIRED_TOKEN_CLEANUP));
        assertTrue(
                Boolean.TRUE.equals(acquiredAfterCommit), "Lock should be acquired after commit");
    }

    @Test
    @DisplayName("3. Different jobs do not block each other")
    void differentJobsDoNotBlockEachOther() {
        TransactionTemplate tx1 = new TransactionTemplate(transactionManager);
        TransactionTemplate tx2 = new TransactionTemplate(transactionManager);
        tx2.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx1.execute(
                status1 -> {
                    boolean acquired1 =
                            scheduledJobLockService.tryAcquireForCurrentTransaction(
                                    ScheduledJob.EXPIRED_TOKEN_CLEANUP);
                    assertTrue(acquired1);

                    Boolean acquired2 =
                            tx2.execute(
                                    status2 ->
                                            scheduledJobLockService.tryAcquireForCurrentTransaction(
                                                    ScheduledJob.SIGNING_KEY_RETIREMENT));
                    assertTrue(
                            Boolean.TRUE.equals(acquired2),
                            "Different job should acquire its own independent lock");

                    return null;
                });
    }

    @Test
    @DisplayName("4. Advisory lock requires an active transaction")
    void lockRequiresTransaction() {
        assertThrows(
                IllegalTransactionStateException.class,
                () ->
                        scheduledJobLockService.tryAcquireForCurrentTransaction(
                                ScheduledJob.EXPIRED_TOKEN_CLEANUP));
    }
}
