package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.authvane.core.model.MailOutboxMessage;
import dev.authvane.core.model.MailOutboxStatus;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class MailOutboxTest {

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            // PostgreSQL TIMESTAMPTZ stores microsecond precision; truncate Linux nanosecond clocks
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MICROS));
        }
    }

    @Autowired private MailService mailService;

    @Autowired private MailOutboxRepository mailOutboxRepository;

    @Autowired private MailOutboxDispatcherService dispatcherService;

    @Autowired private MutableClock clock;

    @Autowired private PlatformTransactionManager transactionManager;

    @MockitoBean private MailDeliveryService mailDeliveryService;

    @BeforeEach
    void setUp() {
        mailOutboxRepository.deleteAll();
        reset(mailDeliveryService);
    }

    @Test
    @DisplayName("1. send stores encrypted pending row without raw token")
    void sendStoresEncryptedPendingRow() {
        String token = "secret-token-xyz-123";
        MailMessage msg =
                new MailMessage(
                        "user@example.test",
                        "Sender",
                        "Reset Password",
                        "reset-template",
                        Map.of("actionUrl", "https://example.test/reset#token=" + token));

        mailService.send(msg);

        List<MailOutboxMessage> rows = mailOutboxRepository.findAll();
        assertEquals(1, rows.size());
        MailOutboxMessage row = rows.get(0);
        assertEquals("user@example.test", row.getRecipient());
        assertEquals("Reset Password", row.getSubject());
        assertEquals(MailOutboxStatus.PENDING, row.getStatus());
        assertEquals(0, row.getAttempts());
        assertNotNull(row.getVariablesEncrypted());
        assertFalse(
                row.getVariablesEncrypted().contains(token),
                "Encrypted variables must not contain raw token plaintext");
    }

    @Test
    @DisplayName("2. dispatch delivers decrypted message and deletes row")
    void dispatchDeliversDecryptedMessageAndDeletesRow() throws Exception {
        MailMessage msg =
                new MailMessage(
                        "user2@example.test",
                        "Sender",
                        "Welcome",
                        "welcome-template",
                        Map.of("username", "kaan"));

        mailService.send(msg);

        int delivered = dispatcherService.dispatchDue();
        assertEquals(1, delivered);

        ArgumentCaptor<MailMessage> captor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailDeliveryService, times(1)).deliver(captor.capture());
        MailMessage deliveredMsg = captor.getValue();
        assertEquals("user2@example.test", deliveredMsg.to());
        assertEquals("kaan", deliveredMsg.variables().get("username"));

        assertEquals(
                0, mailOutboxRepository.count(), "Row should be deleted after successful delivery");
    }

    @Test
    @DisplayName("3. failed delivery is rescheduled with backoff")
    void failedDeliveryIsRescheduledWithBackoff() throws Exception {
        doThrow(new RuntimeException("SMTP connection refused"))
                .when(mailDeliveryService)
                .deliver(any());

        MailMessage msg =
                new MailMessage(
                        "fail@example.test",
                        "Sender",
                        "Alert",
                        "alert-template",
                        Map.of("key", "val"));

        mailService.send(msg);
        Instant beforeDispatch = clock.instant();

        int delivered = dispatcherService.dispatchDue();
        assertEquals(0, delivered);

        List<MailOutboxMessage> rows = mailOutboxRepository.findAll();
        assertEquals(1, rows.size());
        MailOutboxMessage row = rows.get(0);
        assertEquals(MailOutboxStatus.PENDING, row.getStatus());
        assertEquals(1, row.getAttempts());
        assertNotNull(row.getLastError());
        assertTrue(row.getLastError().contains("SMTP connection refused"));
        assertEquals(beforeDispatch.plusSeconds(30), row.getNextAttemptAt());

        // Second dispatch without advancing clock does not attempt delivery
        dispatcherService.dispatchDue();
        verify(mailDeliveryService, times(1)).deliver(any());

        // Advance clock by 30 seconds -> attempts delivery again
        clock.advance(Duration.ofSeconds(30));
        dispatcherService.dispatchDue();
        verify(mailDeliveryService, times(2)).deliver(any());
    }

    @Test
    @DisplayName("4. row is marked FAILED and payload cleared after max attempts")
    void rowIsMarkedFailedAfterMaxAttempts() throws Exception {
        doThrow(new RuntimeException("Permanent failure")).when(mailDeliveryService).deliver(any());

        MailMessage msg =
                new MailMessage(
                        "max-fail@example.test",
                        "Sender",
                        "Permanent",
                        "perm-template",
                        Map.of("secret", "val"));

        mailService.send(msg);

        for (int i = 0; i < 8; i++) {
            dispatcherService.dispatchDue();
            clock.advance(Duration.ofHours(1));
        }

        List<MailOutboxMessage> rows = mailOutboxRepository.findAll();
        assertEquals(1, rows.size());
        MailOutboxMessage row = rows.get(0);
        assertEquals(MailOutboxStatus.FAILED, row.getStatus());
        assertEquals(8, row.getAttempts());
        assertNull(row.getVariablesEncrypted(), "Variables should be wiped upon permanent failure");
    }

    @Test
    @DisplayName("5. purgeFailed deletes only old failed rows")
    void purgeFailedDeletesOnlyOldFailedRows() {
        MailOutboxMessage failedOld =
                mailOutboxRepository.save(
                        MailOutboxMessage.builder()
                                .recipient("old-fail@example.test")
                                .subject("Old Failed")
                                .templateName("dummy")
                                .status(MailOutboxStatus.FAILED)
                                .attempts(8)
                                .nextAttemptAt(clock.instant())
                                .build());

        // Advance clock by 31 days
        clock.advance(Duration.ofDays(31));

        // Create a pending message now
        mailService.send(
                new MailMessage(
                        "pending-now@example.test", "Sender", "Pending Now", "dummy", Map.of()));

        int purged = dispatcherService.purgeFailed();
        assertEquals(1, purged);

        List<MailOutboxMessage> remaining = mailOutboxRepository.findAll();
        assertEquals(1, remaining.size());
        assertEquals("pending-now@example.test", remaining.get(0).getRecipient());
    }

    @Test
    @DisplayName("6. rolled back transaction does not enqueue mail")
    void rolledBackTransactionDoesNotEnqueue() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(
                status -> {
                    mailService.send(
                            new MailMessage(
                                    "rollback@example.test",
                                    "Sender",
                                    "Rollback",
                                    "dummy",
                                    Map.of()));
                    status.setRollbackOnly();
                    return null;
                });

        assertEquals(0, mailOutboxRepository.count(), "Rollback should prevent outbox insertion");
    }

    @Test
    @DisplayName("7. concurrent dispatchers do not share rows via FOR UPDATE SKIP LOCKED")
    void concurrentDispatchersDoNotShareRows() {
        mailService.send(new MailMessage("c1@example.test", "S", "Sub1", "tpl", Map.of()));
        mailService.send(new MailMessage("c2@example.test", "S", "Sub2", "tpl", Map.of()));

        TransactionTemplate tx1 = new TransactionTemplate(transactionManager);
        TransactionTemplate tx2 = new TransactionTemplate(transactionManager);
        tx2.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx1.execute(
                status1 -> {
                    Instant now = clock.instant();
                    List<MailOutboxMessage> locked1 = mailOutboxRepository.lockDueBatch(now, 1);
                    assertEquals(1, locked1.size());
                    UUID lockedId = locked1.get(0).getId();

                    tx2.execute(
                            status2 -> {
                                List<MailOutboxMessage> locked2 =
                                        mailOutboxRepository.lockDueBatch(now, 10);
                                assertEquals(
                                        1,
                                        locked2.size(),
                                        "Only the unlocked row should be returned");
                                assertNotEquals(lockedId, locked2.get(0).getId());
                                return null;
                            });

                    return null;
                });
    }
}
