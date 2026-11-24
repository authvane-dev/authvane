package com.brehon.core.service.impl;

import com.brehon.core.model.MailOutboxMessage;
import com.brehon.core.model.MailOutboxStatus;
import com.brehon.core.repository.MailOutboxRepository;
import com.brehon.core.service.MailMessage;
import com.brehon.core.service.MailOutboxPayloadService;
import com.brehon.core.service.MailService;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OutboxMailServiceImpl implements MailService {

    private final MailOutboxRepository mailOutboxRepository;
    private final MailOutboxPayloadService payloadService;
    private final Clock clock;

    @Override
    @Transactional
    public void send(MailMessage message) {
        mailOutboxRepository.save(
                MailOutboxMessage.builder()
                        .recipient(message.to())
                        .fromName(message.fromName())
                        .subject(message.subject())
                        .templateName(message.templateName())
                        .variablesEncrypted(
                                payloadService.encrypt(message.to(), message.variables()))
                        .status(MailOutboxStatus.PENDING)
                        .attempts(0)
                        .nextAttemptAt(clock.instant())
                        .build());
    }
}
