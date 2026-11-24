package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.service.KeyEncryptionService;
import jakarta.annotation.PostConstruct;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class KeyEncryptionServiceImpl implements KeyEncryptionService {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final String V2_PREFIX = "v2:";

    private final AuthvaneProperties authvaneProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    private SecretKey secretKey;

    @PostConstruct
    public void init() {
        String keyBase64 = authvaneProperties.getKeyEncryptionKey();
        if (keyBase64 == null || keyBase64.isBlank()) {
            throw new IllegalStateException(
                    "authvane.key-encryption-key is missing or empty. Please set AUTHVANE_KEY_ENCRYPTION_KEY.");
        }

        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(keyBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "authvane.key-encryption-key must be a valid Base64 string.", e);
        }

        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "authvane.key-encryption-key must be exactly 32 bytes (256 bits) when decoded, but was "
                            + keyBytes.length
                            + " bytes.");
        }

        this.secretKey = new SecretKeySpec(keyBytes, ALGORITHM);
    }

    /**
     * Encrypts plaintext bytes using AES-256-GCM with a newly generated 12-byte IV and associated
     * data (AAD).
     *
     * @param plaintext raw bytes to encrypt
     * @param associatedData authenticated additional data bound to the ciphertext
     * @return v2: prefixed Base64-encoded string containing (12-byte IV + ciphertext with auth tag)
     */
    public String encrypt(byte[] plaintext, String associatedData) {
        if (plaintext == null) {
            throw new IllegalArgumentException("Plaintext cannot be null");
        }
        if (associatedData == null || associatedData.isEmpty()) {
            throw new IllegalArgumentException("Associated data cannot be null or empty");
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(
                    Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            cipher.updateAAD(associatedData.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] ciphertext = cipher.doFinal(plaintext);

            byte[] combined =
                    ByteBuffer.allocate(iv.length + ciphertext.length)
                            .put(iv)
                            .put(ciphertext)
                            .array();

            return V2_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt data with AES-GCM", e);
        }
    }

    /**
     * Decrypts Base64-encoded ciphertext (containing IV + ciphertext with auth tag). If v2: prefix
     * is present, verifies associatedData (AAD). If absent, decrypts legacy format.
     *
     * @param encrypted Base64 string or v2:Base64 string
     * @param associatedData authenticated additional data expected for v2 payloads
     * @return decrypted raw plaintext bytes
     */
    public byte[] decrypt(String encrypted, String associatedData) {
        if (encrypted == null || encrypted.isBlank()) {
            throw new IllegalArgumentException("Encrypted content cannot be null or empty");
        }
        try {
            boolean isV2 = encrypted.startsWith(V2_PREFIX);
            String rawBase64 = isV2 ? encrypted.substring(V2_PREFIX.length()) : encrypted;

            byte[] combined = Base64.getDecoder().decode(rawBase64.trim());
            if (combined.length < GCM_IV_LENGTH_BYTES + (GCM_TAG_LENGTH_BITS / 8)) {
                throw new IllegalArgumentException(
                        "Encrypted payload is too short to contain IV and authentication tag");
            }

            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            buffer.get(iv);

            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(
                    Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            if (isV2) {
                if (associatedData == null || associatedData.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Associated data cannot be null or empty for v2 format");
                }
                cipher.updateAAD(associatedData.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return cipher.doFinal(ciphertext);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Decryption failed or payload was tampered with", e);
        }
    }

    public boolean isLegacyFormat(String encrypted) {
        if (encrypted == null) {
            return false;
        }
        return !encrypted.startsWith(V2_PREFIX);
    }
}
