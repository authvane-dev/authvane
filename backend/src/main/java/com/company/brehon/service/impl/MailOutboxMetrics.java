package com.company.brehon.service.impl;

import com.company.brehon.model.MailOutboxStatus;
import com.company.brehon.repository.MailOutboxRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MailOutboxMetrics implements MeterBinder {

    private final MailOutboxRepository mailOutboxRepository;

    @Override
    public void bindTo(MeterRegistry registry) {
        for (MailOutboxStatus status : MailOutboxStatus.values()) {
            Gauge.builder(
                            "brehon.mail.outbox",
                            mailOutboxRepository,
                            repository -> repository.countByStatus(status))
                    .tag("status", status.name())
                    .description("Number of mail outbox rows by status")
                    .register(registry);
        }
    }
}
