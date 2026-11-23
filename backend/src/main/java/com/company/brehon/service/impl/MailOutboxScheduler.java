package com.company.brehon.service.impl;

import com.company.brehon.service.MailOutboxDispatcherService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "brehon.mail.outbox.dispatcher-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class MailOutboxScheduler {

    private final MailOutboxDispatcherService dispatcher;

    @Scheduled(fixedDelayString = "${brehon.mail.outbox.poll-interval:PT5S}")
    public void dispatch() {
        dispatcher.dispatchDue();
    }

    @Scheduled(cron = "${brehon.mail.outbox.purge-cron:0 30 3 * * *}")
    public void purge() {
        dispatcher.purgeFailed();
    }
}
