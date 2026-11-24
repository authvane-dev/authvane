package com.authvane.core.service.impl;

import com.authvane.core.model.MailOutboxMessage;
import com.authvane.core.model.MailOutboxStatus;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.service.MailMessage;
import com.authvane.core.service.MailOutboxPayloadService;
import com.authvane.core.service.MailService;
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
