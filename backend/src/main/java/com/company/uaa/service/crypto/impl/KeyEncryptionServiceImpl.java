package com.company.uaa.service.crypto.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.service.crypto.KeyEncryptionService;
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

    private final UaaProperties uaaProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    private SecretKey secretKey;

    @PostConstruct
    public void init() {
        String keyBase64 = uaaProperties.getKeyEncryptionKey();
        if (keyBase64 == null || keyBase64.isBlank()) {
            throw new IllegalStateException(
                    "uaa.key-encryption-key is missing or empty. Please set UAA_KEY_ENCRYPTION_KEY.");
        }

        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(keyBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "uaa.key-encryption-key must be a valid Base64 string.", e);
        }

        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "uaa.key-encryption-key must be exactly 32 bytes (256 bits) when decoded, but was "
                            + keyBytes.length
                            + " bytes.");
        }

        this.secretKey = new SecretKeySpec(keyBytes, ALGORITHM);
    }

    /**
     * Encrypts plaintext bytes using AES-256-GCM with a newly generated 12-byte IV.
     *
     * @param plaintext raw bytes to encrypt
     * @return Base64-encoded string containing (12-byte IV + ciphertext with auth tag)
     */
    public String encrypt(byte[] plaintext) {
        if (plaintext == null) {
            throw new IllegalArgumentException("Plaintext cannot be null");
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(
                    Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);

            byte[] combined =
                    ByteBuffer.allocate(iv.length + ciphertext.length)
                            .put(iv)
                            .put(ciphertext)
                            .array();

            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt data with AES-GCM", e);
        }
    }

    /**
     * Decrypts Base64-encoded ciphertext (containing IV + ciphertext with auth tag).
     *
     * @param encrypted Base64 string from encrypt()
     * @return decrypted raw plaintext bytes
     */
    public byte[] decrypt(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) {
            throw new IllegalArgumentException("Encrypted content cannot be null or empty");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted.trim());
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
            return cipher.doFinal(ciphertext);
        } catch (Exception e) {
            throw new IllegalArgumentException("Decryption failed or payload was tampered with", e);
        }
    }
}
