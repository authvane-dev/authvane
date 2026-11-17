package com.company.uaa.service.mail.impl;

import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.mail.MailTemplateService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Service
@RequiredArgsConstructor
public class SmtpMailServiceImpl implements MailService {

    private final JavaMailSender javaMailSender;
    private final MailTemplateService templateRenderer;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${uaa.mail.from:no-reply@uaa.company.com}")
    private String defaultFromAddress;

    @Value("${uaa.mail.platform-name:UAA Platform}")
    private String platformName;

    @Override
    public void send(MailMessage message) {
        eventPublisher.publishEvent(message);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleMailEvent(MailMessage message) {
        try {
            sendInternal(message);
        } catch (Exception e) {
            log.error("Failed to send email to {}", message.to(), e);
        }
    }

    public void sendInternal(MailMessage message)
            throws MessagingException, UnsupportedEncodingException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper =
                new MimeMessageHelper(
                        mimeMessage,
                        MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                        StandardCharsets.UTF_8.name());

        String fromName =
                message.fromName() != null && !message.fromName().isBlank()
                        ? message.fromName()
                        : platformName;

        helper.setFrom(defaultFromAddress, fromName);
        helper.setTo(message.to());
        helper.setSubject(message.subject());

        String htmlContent = templateRenderer.render(message.templateName(), message.variables());
        helper.setText(htmlContent, true);

        javaMailSender.send(mimeMessage);
        log.info("Email sent successfully to {}", message.to());
    }
}
