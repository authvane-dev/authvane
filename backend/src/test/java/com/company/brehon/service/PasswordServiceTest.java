package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.company.brehon.service.impl.PasswordServiceImpl;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordServiceTest {

    private PasswordService passwordService;

    @BeforeEach
    void setUp() {
        String idForEncode = "argon2";
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put(idForEncode, Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8());
        PasswordEncoder passwordEncoder = new DelegatingPasswordEncoder(idForEncode, encoders);
        passwordService = new PasswordServiceImpl(passwordEncoder);
    }

    @Test
    @DisplayName("Password hashing and matching should work correctly")
    void testHashAndMatches() {
        String rawPassword = "StrongPassword123!";
        String hash = passwordService.hash(rawPassword);

        assertNotNull(hash);
        assertTrue(hash.startsWith("{argon2}"));
        assertTrue(passwordService.matches(rawPassword, hash));
        assertFalse(passwordService.matches("WrongPassword", hash));
    }

    @Test
    @DisplayName(
            "matchesOrDummy should return false for null and blank hash without throwing exception")
    void testMatchesOrDummyWithNullAndBlank() {
        assertFalse(passwordService.matchesOrDummy("AnyPassword", null));
        assertFalse(passwordService.matchesOrDummy("AnyPassword", ""));
        assertFalse(passwordService.matchesOrDummy("AnyPassword", "   "));
    }
}
