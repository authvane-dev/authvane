package com.company.uaa.service.client.impl;

import com.company.uaa.repository.ClientRepository;
import com.company.uaa.service.client.ClientIdGeneratorService;
import java.security.SecureRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ClientIdGeneratorServiceImpl implements ClientIdGeneratorService {

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz";
    private static final int RANDOM_CHARS_LENGTH = 20;
    private static final String PREFIX = "cl_";

    private final SecureRandom secureRandom = new SecureRandom();
    private final ClientRepository clientRepository;

    public String generateUniqueClientId() {
        while (true) {
            String candidate = generateCandidate();
            if (clientRepository.findByClientId(candidate).isEmpty()) {
                return candidate;
            }
        }
    }

    private String generateCandidate() {
        StringBuilder sb = new StringBuilder(PREFIX.length() + RANDOM_CHARS_LENGTH);
        sb.append(PREFIX);
        for (int i = 0; i < RANDOM_CHARS_LENGTH; i++) {
            int index = secureRandom.nextInt(ALPHABET.length());
            sb.append(ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
