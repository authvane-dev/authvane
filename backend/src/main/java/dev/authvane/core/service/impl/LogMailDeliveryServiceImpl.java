package dev.authvane.core.service.impl;

import dev.authvane.core.config.SmtpNotConfiguredCondition;
import dev.authvane.core.service.MailDeliveryService;
import dev.authvane.core.service.MailMessage;
import dev.authvane.core.service.PiiMasking;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Conditional(SmtpNotConfiguredCondition.class)
public class LogMailDeliveryServiceImpl implements MailDeliveryService {

    private static final String PLATFORM_TEMPLATE_PREFIX = "platform-";

    @EventListener(ApplicationReadyEvent.class)
    public void logStartupNotice() {
        log.warn(
                "SMTP is not configured (SPRING_MAIL_HOST is empty). Platform email links will be"
                        + " written to the log; app user emails will not be sent.");
    }

    @Override
    public void deliver(MailMessage message) {
        String maskedRecipient = PiiMasking.maskEmail(message.to());
        String templateName = message.templateName();

        if (templateName != null && templateName.startsWith(PLATFORM_TEMPLATE_PREFIX)) {
            String links = extractLinks(message.variables());
            if (links.isEmpty()) {
                log.warn(
                        "SMTP is not configured; email \"{}\" for {} was not sent.",
                        message.subject(),
                        maskedRecipient);
            } else {
                log.warn(
                        "SMTP is not configured; email \"{}\" for {} was not sent. Links: {}",
                        message.subject(),
                        maskedRecipient,
                        links);
            }
            return;
        }

        // App user emails belong to end users; never log their links or template variables
        log.warn(
                "SMTP is not configured; email with template \"{}\" for {} was not sent.",
                templateName,
                maskedRecipient);
    }

    private String extractLinks(Map<String, Object> variables) {
        if (variables == null || variables.isEmpty()) {
            return "";
        }
        return variables.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getKey().endsWith("Url"))
                .filter(entry -> entry.getValue() != null)
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
    }
}
