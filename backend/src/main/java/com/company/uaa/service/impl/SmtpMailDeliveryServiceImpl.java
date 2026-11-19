package com.company.uaa.service.impl;

import com.company.uaa.service.MailDeliveryService;
import com.company.uaa.service.MailMessage;
import com.company.uaa.service.MailTemplateService;
import com.company.uaa.service.PiiMasking;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SmtpMailDeliveryServiceImpl implements MailDeliveryService {

    private final JavaMailSender javaMailSender;
    private final MailTemplateService templateRenderer;

    @Value("${uaa.mail.from:no-reply@uaa.company.com}")
    private String defaultFromAddress;

    @Value("${uaa.mail.platform-name:UAA Platform}")
    private String platformName;

    @Override
    public void deliver(MailMessage message) throws Exception {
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
        log.info("Email sent successfully to {}", PiiMasking.maskEmail(message.to()));
    }
}
