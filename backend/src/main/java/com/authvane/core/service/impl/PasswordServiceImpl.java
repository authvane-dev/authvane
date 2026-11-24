package com.authvane.core.service.impl;

import com.authvane.core.service.PasswordService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class PasswordServiceImpl implements PasswordService {

    static final String DUMMY_PASSWORD = "authvane-dummy-password-for-timing-equalization";

    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    public PasswordServiceImpl(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode(DUMMY_PASSWORD);
    }

    String dummyHash() {
        return dummyHash;
    }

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
            passwordEncoder.matches(rawPassword != null ? rawPassword : "", dummyHash);
            return false;
        }
        return matches(rawPassword, hashOrNull);
    }
}
