package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import com.company.brehon.model.MailOutboxStatus;
import com.company.brehon.repository.MailOutboxRepository;
import com.company.brehon.service.impl.MailOutboxMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MailOutboxMetricsTest {

    @Mock private MailOutboxRepository mailOutboxRepository;

    @Test
    @DisplayName("bindTo should register gauges reflecting repository counts per status")
    void testBindTo() {
        when(mailOutboxRepository.countByStatus(MailOutboxStatus.PENDING)).thenReturn(3L);
        when(mailOutboxRepository.countByStatus(MailOutboxStatus.FAILED)).thenReturn(1L);

        MailOutboxMetrics metrics = new MailOutboxMetrics(mailOutboxRepository);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        metrics.bindTo(registry);

        double pendingCount =
                registry.get("brehon.mail.outbox").tag("status", "PENDING").gauge().value();
        double failedCount =
                registry.get("brehon.mail.outbox").tag("status", "FAILED").gauge().value();

        assertEquals(3.0, pendingCount);
        assertEquals(1.0, failedCount);
    }
}
