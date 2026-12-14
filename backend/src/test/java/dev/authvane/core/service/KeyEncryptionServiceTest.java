package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.service.impl.KeyEncryptionServiceImpl;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KeyEncryptionServiceTest {

    private KeyEncryptionService service;
    private AuthvaneProperties properties;

    // 32-byte key base64 encoded
    private static final String VALID_KEY_BASE64 =
            Base64.getEncoder()
                    .encodeToString(
                            "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8));

    private static final String DEFAULT_AAD = "signing-key|test-app|test-kid";

    @BeforeEach
    void setUp() {
        properties = new AuthvaneProperties();
        properties.setKeyEncryptionKey(VALID_KEY_BASE64);
        service = new KeyEncryptionServiceImpl(properties);
        service.init();
    }

    @Test
    @DisplayName("Encryption and decryption are reversible")
    void testEncryptDecryptReversible() {
        byte[] plaintext = "RSA_PRIVATE_KEY_DATA_HERE_12345".getBytes(StandardCharsets.UTF_8);

        String encrypted = service.encrypt(plaintext, DEFAULT_AAD);
        assertNotNull(encrypted);
        assertNotEquals(new String(plaintext, StandardCharsets.UTF_8), encrypted);

        byte[] decrypted = service.decrypt(encrypted, DEFAULT_AAD);
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    @DisplayName("Encrypting the same plaintext twice yields different ciphertext due to random IV")
    void testDifferentIvEachTime() {
        byte[] plaintext = "CONSTANT_PLAINTEXT_VALUE".getBytes(StandardCharsets.UTF_8);

        String enc1 = service.encrypt(plaintext, DEFAULT_AAD);
        String enc2 = service.encrypt(plaintext, DEFAULT_AAD);

        assertNotEquals(enc1, enc2);
        assertArrayEquals(plaintext, service.decrypt(enc1, DEFAULT_AAD));
        assertArrayEquals(plaintext, service.decrypt(enc2, DEFAULT_AAD));
    }

    @Test
    @DisplayName("Tampered ciphertext fails decryption")
    void testTamperedCiphertextFails() {
        byte[] plaintext = "TOP_SECRET_SIGNING_KEY".getBytes(StandardCharsets.UTF_8);
        String encrypted = service.encrypt(plaintext, DEFAULT_AAD);

        // Strip v2: prefix
        String rawBase64 = encrypted.substring(3);
        byte[] decoded = Base64.getDecoder().decode(rawBase64);
        // Tamper with the last byte
        decoded[decoded.length - 1] ^= 0x01;
        String tampered = "v2:" + Base64.getEncoder().encodeToString(decoded);

        assertThrows(IllegalArgumentException.class, () -> service.decrypt(tampered, DEFAULT_AAD));
    }

    @Test
    @DisplayName("v2 round trip starts with v2: and decrypts with matching AAD")
    void v2RoundTrip() {
        byte[] plaintext = "TEST_V2_ROUND_TRIP_PAYLOAD".getBytes(StandardCharsets.UTF_8);
        String aadd = "signing-key|app-123|kid-abc";

        String encrypted = service.encrypt(plaintext, aadd);
        assertTrue(encrypted.startsWith("v2:"));
        assertFalse(service.isLegacyFormat(encrypted));

        byte[] decrypted = service.decrypt(encrypted, aadd);
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    @DisplayName("Wrong associated data fails decryption")
    void wrongAssociatedDataFails() {
        byte[] plaintext = "SECRET_PAYLOAD".getBytes(StandardCharsets.UTF_8);
        String correctAad = "signing-key|app-1|kid-1";
        String wrongAad = "signing-key|app-2|kid-2";

        String encrypted = service.encrypt(plaintext, correctAad);
        assertThrows(IllegalArgumentException.class, () -> service.decrypt(encrypted, wrongAad));
    }

    @Test
    @DisplayName("Legacy format without v2 prefix still decrypts without AAD")
    void legacyFormatStillDecrypts() throws Exception {
        byte[] plaintext = "LEGACY_RSA_PRIVATE_KEY".getBytes(StandardCharsets.UTF_8);

        // Manually encrypt with AES/GCM/NoPadding without AAD
        byte[] keyBytes = Base64.getDecoder().decode(VALID_KEY_BASE64);
        javax.crypto.SecretKey key = new javax.crypto.spec.SecretKeySpec(keyBytes, "AES");
        byte[] iv = new byte[12];
        new java.security.SecureRandom().nextBytes(iv);

        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(
                javax.crypto.Cipher.ENCRYPT_MODE,
                key,
                new javax.crypto.spec.GCMParameterSpec(128, iv));
        byte[] ciphertext = cipher.doFinal(plaintext);

        byte[] combined =
                java.nio.ByteBuffer.allocate(iv.length + ciphertext.length)
                        .put(iv)
                        .put(ciphertext)
                        .array();
        String legacyEncrypted = Base64.getEncoder().encodeToString(combined);

        assertTrue(service.isLegacyFormat(legacyEncrypted));

        byte[] decrypted = service.decrypt(legacyEncrypted, "any-aad-ignored-for-legacy");
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    @DisplayName("Initialization fails if key is missing or invalid size")
    void testInitFailsOnInvalidKey() {
        AuthvaneProperties missingKeyProps = new AuthvaneProperties();
        missingKeyProps.setKeyEncryptionKey(null);
        KeyEncryptionService s1 = new KeyEncryptionServiceImpl(missingKeyProps);
        assertThrows(IllegalStateException.class, s1::init);

        AuthvaneProperties shortKeyProps = new AuthvaneProperties();
        shortKeyProps.setKeyEncryptionKey(
                Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8)));
        KeyEncryptionService s2 = new KeyEncryptionServiceImpl(shortKeyProps);
        assertThrows(IllegalStateException.class, s2::init);
    }
}
