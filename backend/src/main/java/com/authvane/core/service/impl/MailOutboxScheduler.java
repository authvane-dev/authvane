package com.authvane.core.service.impl;

import com.authvane.core.service.MailOutboxDispatcherService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "authvane.mail.outbox.dispatcher-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class MailOutboxScheduler {

    private final MailOutboxDispatcherService dispatcher;

    @Scheduled(fixedDelayString = "${authvane.mail.outbox.poll-interval:PT5S}")
    public void dispatch() {
        dispatcher.dispatchDue();
    }

    @Scheduled(cron = "${authvane.mail.outbox.purge-cron:0 30 3 * * *}")
    public void purge() {
        dispatcher.purgeFailed();
    }
}
