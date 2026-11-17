package com.company.uaa.service.crypto;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.service.crypto.impl.KeyEncryptionServiceImpl;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KeyEncryptionServiceTest {

    private KeyEncryptionService service;
    private UaaProperties properties;

    // 32-byte key base64 encoded
    private static final String VALID_KEY_BASE64 =
            Base64.getEncoder()
                    .encodeToString(
                            "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8));

    @BeforeEach
    void setUp() {
        properties = new UaaProperties();
        properties.setKeyEncryptionKey(VALID_KEY_BASE64);
        service = new KeyEncryptionServiceImpl(properties);
        service.init();
    }

    @Test
    @DisplayName("Encryption and decryption are reversible")
    void testEncryptDecryptReversible() {
        byte[] plaintext = "RSA_PRIVATE_KEY_DATA_HERE_12345".getBytes(StandardCharsets.UTF_8);

        String encrypted = service.encrypt(plaintext);
        assertNotNull(encrypted);
        assertNotEquals(new String(plaintext, StandardCharsets.UTF_8), encrypted);

        byte[] decrypted = service.decrypt(encrypted);
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    @DisplayName("Encrypting the same plaintext twice yields different ciphertext due to random IV")
    void testDifferentIvEachTime() {
        byte[] plaintext = "CONSTANT_PLAINTEXT_VALUE".getBytes(StandardCharsets.UTF_8);

        String enc1 = service.encrypt(plaintext);
        String enc2 = service.encrypt(plaintext);

        assertNotEquals(enc1, enc2);
        assertArrayEquals(plaintext, service.decrypt(enc1));
        assertArrayEquals(plaintext, service.decrypt(enc2));
    }

    @Test
    @DisplayName("Tampered ciphertext fails decryption")
    void testTamperedCiphertextFails() {
        byte[] plaintext = "TOP_SECRET_SIGNING_KEY".getBytes(StandardCharsets.UTF_8);
        String encrypted = service.encrypt(plaintext);

        byte[] decoded = Base64.getDecoder().decode(encrypted);
        // Tamper with the last byte
        decoded[decoded.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(decoded);

        assertThrows(IllegalArgumentException.class, () -> service.decrypt(tampered));
    }

    @Test
    @DisplayName("Initialization fails if key is missing or invalid size")
    void testInitFailsOnInvalidKey() {
        UaaProperties missingKeyProps = new UaaProperties();
        missingKeyProps.setKeyEncryptionKey(null);
        KeyEncryptionService s1 = new KeyEncryptionServiceImpl(missingKeyProps);
        assertThrows(IllegalStateException.class, s1::init);

        UaaProperties shortKeyProps = new UaaProperties();
        shortKeyProps.setKeyEncryptionKey(
                Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8)));
        KeyEncryptionService s2 = new KeyEncryptionServiceImpl(shortKeyProps);
        assertThrows(IllegalStateException.class, s2::init);
    }
}
