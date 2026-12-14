package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.MailOutboxMessage;
import dev.authvane.core.model.MailOutboxStatus;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.service.MailDeliveryService;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.MailOutboxDispatcherService;
import dev.authvane.core.service.MailOutboxPayloadService;
import dev.authvane.core.service.PiiMasking;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailOutboxDispatcherServiceImpl implements MailOutboxDispatcherService {

    public static final int MAX_ATTEMPTS = 8;
    private static final int BATCH_SIZE = 20;
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);
    private static final int MAX_ERROR_LENGTH = 1000;

    private final MailOutboxRepository mailOutboxRepository;
    private final MailDeliveryService mailDeliveryService;
    private final MailOutboxPayloadService payloadService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

    @Override
    @Transactional
    public int dispatchDue() {
        Instant now = clock.instant();
        List<MailOutboxMessage> batch = mailOutboxRepository.lockDueBatch(now, BATCH_SIZE);
        int delivered = 0;
        for (MailOutboxMessage row : batch) {
            try {
                mailDeliveryService.deliver(toMailMessage(row));
                mailOutboxRepository.delete(row);
                delivered++;
            } catch (Exception e) {
                registerFailure(row, e, now);
            }
        }
        return delivered;
    }

    @Override
    @Transactional
    public int purgeFailed() {
        Instant threshold =
                clock.instant().minus(authvaneProperties.getCleanup().getFailedMailRetention());
        return mailOutboxRepository.deleteByStatusCreatedBefore(MailOutboxStatus.FAILED, threshold);
    }

    private MailMessage toMailMessage(MailOutboxMessage row) {
        return new MailMessage(
                row.getRecipient(),
                row.getFromName(),
                row.getSubject(),
                row.getTemplateName(),
                payloadService.decrypt(row.getRecipient(), row.getVariablesEncrypted()));
    }

    private void registerFailure(MailOutboxMessage row, Exception error, Instant now) {
        int attempts = row.getAttempts() + 1;
        row.setAttempts(attempts);
        row.setLastError(truncate(error.getClass().getSimpleName() + ": " + error.getMessage()));

        if (attempts >= MAX_ATTEMPTS) {
            row.setStatus(MailOutboxStatus.FAILED);
            row.setVariablesEncrypted(null);
            log.error(
                    "Giving up on email id={} to {} after {} attempts",
                    row.getId(),
                    PiiMasking.maskEmail(row.getRecipient()),
                    attempts,
                    error);
        } else {
            row.setNextAttemptAt(now.plus(backoffFor(attempts)));
            log.warn(
                    "Email id={} to {} failed on attempt {}; retrying at {}",
                    row.getId(),
                    PiiMasking.maskEmail(row.getRecipient()),
                    attempts,
                    row.getNextAttemptAt());
        }
        mailOutboxRepository.save(row);
    }

    private static Duration backoffFor(int attempts) {
        Duration backoff = BASE_BACKOFF.multipliedBy(1L << (attempts - 1));
        return backoff.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff;
    }

    private static String truncate(String value) {
        if (value == null || value.length() <= MAX_ERROR_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_ERROR_LENGTH);
    }
}
