package com.company.uaa.service.mail.impl;

import com.company.uaa.service.crypto.KeyEncryptionService;
import com.company.uaa.service.mail.MailOutboxPayloadService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MailOutboxPayloadServiceImpl implements MailOutboxPayloadService {

    private static final TypeReference<Map<String, Object>> VARIABLES_TYPE =
            new TypeReference<>() {};

    private final KeyEncryptionService keyEncryptionService;
    private final ObjectMapper objectMapper;

    @Override
    public String encrypt(String recipient, Map<String, Object> variables) {
        try {
            byte[] json =
                    objectMapper.writeValueAsBytes(
                            variables != null ? variables : Collections.emptyMap());
            return keyEncryptionService.encrypt(json, associatedData(recipient));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt mail outbox payload", e);
        }
    }

    @Override
    public Map<String, Object> decrypt(String recipient, String encrypted) {
        try {
            byte[] json = keyEncryptionService.decrypt(encrypted, associatedData(recipient));
            return objectMapper.readValue(new String(json, StandardCharsets.UTF_8), VARIABLES_TYPE);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to decrypt mail outbox payload", e);
        }
    }

    private static String associatedData(String recipient) {
        return "mail_outbox:" + recipient;
    }
}
