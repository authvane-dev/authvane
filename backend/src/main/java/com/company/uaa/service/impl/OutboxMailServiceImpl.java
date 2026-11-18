package com.company.uaa.service.mail.impl;

import com.company.uaa.model.entity.MailOutboxMessage;
import com.company.uaa.model.enums.MailOutboxStatus;
import com.company.uaa.repository.MailOutboxRepository;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailOutboxPayloadService;
import com.company.uaa.service.mail.MailService;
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
