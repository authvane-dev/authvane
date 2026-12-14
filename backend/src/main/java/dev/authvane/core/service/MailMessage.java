package dev.authvane.core.service;

import java.util.Map;

public record MailMessage(
        String to,
        String fromName,
        String subject,
        String templateName,
        Map<String, Object> variables) {}
