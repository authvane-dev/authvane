package com.company.brehon.service.impl;

import com.company.brehon.service.SecureTokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

@Service
public class SecureTokenServiceImpl implements SecureTokenService {

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Generates a 256-bit cryptographically secure random token in URL-safe Base64 without padding
     * (43 characters).
     */
    public String generate256BitToken() {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    /**
     * Computes the SHA-256 digest of the given input string and returns it as a lowercase hex
     * string.
     */
    public String sha256Hex(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Value to hash cannot be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
