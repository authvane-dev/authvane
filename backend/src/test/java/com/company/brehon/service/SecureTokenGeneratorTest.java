package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.company.brehon.service.impl.SecureTokenServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SecureTokenGeneratorTest {

    private SecureTokenService tokenGenerator;

    @BeforeEach
    void setUp() {
        tokenGenerator = new SecureTokenServiceImpl();
    }

    @Test
    @DisplayName("Generated token should be exactly 43 characters long")
    void testTokenLength() {
        String token = tokenGenerator.generate256BitToken();
        assertNotNull(token);
        assertEquals(
                43,
                token.length(),
                "256-bit unpadded base64url token must be exactly 43 characters");
    }

    @Test
    @DisplayName("Consecutive generated tokens should be distinct")
    void testTokensAreDistinct() {
        String token1 = tokenGenerator.generate256BitToken();
        String token2 = tokenGenerator.generate256BitToken();
        assertNotEquals(token1, token2, "Consecutive tokens must be distinct");
    }

    @Test
    @DisplayName("sha256Hex should produce expected hex digest for known input")
    void testSha256HexKnownInput() {
        // SHA-256("hello") = 2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824
        String hash = tokenGenerator.sha256Hex("hello");
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", hash);
    }
}
