package dev.authvane.core.service.impl;

import dev.authvane.core.model.MailOutboxMessage;
import dev.authvane.core.model.MailOutboxStatus;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.MailOutboxPayloadService;
import dev.authvane.core.service.MailService;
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
