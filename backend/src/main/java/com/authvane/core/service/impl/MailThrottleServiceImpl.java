package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.model.MailThrottleCategory;
import com.authvane.core.model.MailThrottleEvent;
import com.authvane.core.model.MailThrottleScope;
import com.authvane.core.repository.MailThrottleEventRepository;
import com.authvane.core.service.MailThrottleService;
import com.authvane.core.service.PiiMasking;
import com.authvane.core.service.SecureTokenService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailThrottleServiceImpl implements MailThrottleService {

    private final MailThrottleEventRepository mailThrottleEventRepository;
    private final SecureTokenService secureTokenService;
    private final AuthvaneProperties authvaneProperties;
    private final MeterRegistry meterRegistry;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryAcquire(
            MailThrottleScope scope, MailThrottleCategory category, String email) {
        AuthvaneProperties.MailThrottle settings =
                authvaneProperties.getSecurity().getMailThrottle();
        if (!settings.isEnabled()) {
            return true;
        }
        String normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        String key =
                secureTokenService.sha256Hex(
                        scope.value() + "|" + category + "|" + normalizedEmail);
        // Serializes concurrent requests for the same recipient across instances
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> {}, key);
        Instant now = clock.instant();
        Instant since = now.minus(settings.getWindow());
        if (mailThrottleEventRepository.countByThrottleKeyAndCreatedAtAfter(key, since)
                >= settings.getMaxPerRecipient()) {
            meterRegistry
                    .counter(
                            "authvane.mail.throttled",
                            "scope",
                            scope.tag(),
                            "category",
                            category.name())
                    .increment();
            log.warn(
                    "Throttled {} email to {} in scope {}",
                    category,
                    PiiMasking.maskEmail(normalizedEmail),
                    scope.tag());
            return false;
        }
        mailThrottleEventRepository.save(
                MailThrottleEvent.builder().throttleKey(key).createdAt(now).build());
        return true;
    }
}
