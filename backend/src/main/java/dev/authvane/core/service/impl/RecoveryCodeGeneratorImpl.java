package dev.authvane.core.service.impl;

import dev.authvane.core.service.RecoveryCodeGenerator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class RecoveryCodeGeneratorImpl implements RecoveryCodeGenerator {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Override
    public List<String> generate(int count, int length) {
        if (count < 1 || length < 2) {
            throw new IllegalArgumentException(
                    "Recovery code count must be >= 1 and length must be >= 2");
        }
        Set<String> seen = new HashSet<>(count);
        List<String> codes = new ArrayList<>(count);
        int split = length / 2;
        while (codes.size() < count) {
            StringBuilder raw = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                raw.append(ALPHABET.charAt(SECURE_RANDOM.nextInt(ALPHABET.length())));
            }
            String normalized = raw.toString();
            if (seen.add(normalized)) {
                codes.add(normalized.substring(0, split) + "-" + normalized.substring(split));
            }
        }
        return codes;
    }

    @Override
    public String normalize(String rawCode) {
        if (rawCode == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(rawCode.length());
        for (int i = 0; i < rawCode.length(); i++) {
            char c = rawCode.charAt(i);
            if (!Character.isWhitespace(c) && c != '-') {
                out.append(c);
            }
        }
        return out.toString().toUpperCase(Locale.ROOT);
    }

    @Override
    public String hash(String normalizedCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(normalizedCode.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
