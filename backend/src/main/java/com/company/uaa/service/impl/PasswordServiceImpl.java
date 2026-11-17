package com.company.uaa.service.impl;

import com.company.uaa.service.PasswordService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PasswordServiceImpl implements PasswordService {

    private final PasswordEncoder passwordEncoder;

    // Pre-computed valid Argon2id hash for constant-time dummy verification when user is not found
    private static final String DUMMY_HASH =
            "{argon2}$argon2id$v=19$m=16384,t=2,p=1$ZHVtbXlzYWx0MTIzNDU2Nw$dummyhashdummyhashdummyhashdummyhashdummyhash";

    public String hash(String rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("Raw password cannot be null");
        }
        return passwordEncoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String hash) {
        if (rawPassword == null || hash == null) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, hash);
    }

    /**
     * Constant-time matching to prevent timing attacks when an account does not exist or has a null
     * hash. Always returns false if hashOrNull is null or blank.
     */
    public boolean matchesOrDummy(String rawPassword, String hashOrNull) {
        if (hashOrNull == null || hashOrNull.isBlank()) {
            try {
                passwordEncoder.matches(rawPassword != null ? rawPassword : "", DUMMY_HASH);
            } catch (Exception ignored) {
                // Ignore any mismatch or decode error on dummy hash
            }
            return false;
        }
        return matches(rawPassword, hashOrNull);
    }
}
