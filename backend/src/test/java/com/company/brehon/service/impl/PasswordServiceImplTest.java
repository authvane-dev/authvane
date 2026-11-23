package com.company.brehon.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordServiceImplTest {

    private PasswordEncoder passwordEncoderSpy;
    private PasswordServiceImpl passwordService;

    @BeforeEach
    void setUp() {
        String idForEncode = "argon2";
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put(idForEncode, Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8());
        PasswordEncoder realEncoder = new DelegatingPasswordEncoder(idForEncode, encoders);
        passwordEncoderSpy = spy(realEncoder);
        passwordService = new PasswordServiceImpl(passwordEncoderSpy);
    }

    @Test
    @DisplayName("dummyHash() value starts with {argon2}$argon2id$ and matches DUMMY_PASSWORD")
    void dummyHashIsAValidArgon2Hash() {
        String dummyHash = passwordService.dummyHash();
        assertNotNull(dummyHash);
        assertTrue(
                dummyHash.startsWith("{argon2}$argon2id$"),
                "Expected dummyHash to start with {argon2}$argon2id$, got: " + dummyHash);
        assertTrue(passwordEncoderSpy.matches(PasswordServiceImpl.DUMMY_PASSWORD, dummyHash));
    }

    @Test
    @DisplayName(
            "matchesOrDummy runs the encoder spy for missing hash exactly once and returns false")
    void matchesOrDummyRunsTheEncoderForMissingHash() {
        boolean result = passwordService.matchesOrDummy("x", null);
        assertFalse(result);
        verify(passwordEncoderSpy, times(1)).matches("x", passwordService.dummyHash());
    }
}
