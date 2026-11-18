package com.company.uaa.service.mail;

import java.util.Map;

public interface MailOutboxPayloadService {
    String encrypt(String recipient, Map<String, Object> variables);

    Map<String, Object> decrypt(String recipient, String encrypted);
}
