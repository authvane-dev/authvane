package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.jwk.RSAKey;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.SigningKey;
import dev.authvane.core.model.SigningKeyStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.SigningKeyRepository;
import dev.authvane.core.service.impl.SigningKeyServiceImpl;
import dev.authvane.core.support.IntegrationTest;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

@IntegrationTest
class SigningKeyEncryptionUpgradeTest {

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private SigningKeyEncryptionUpgradeService signingKeyEncryptionUpgradeService;

    @Autowired private KeyEncryptionService keyEncryptionService;

    @Autowired private PasswordService passwordService;

    @Value("${authvane.key-encryption-key}")
    private String kekBase64;

    @Test
    @DisplayName("Upgrades legacy un-prefixed signing key to v2 format with AAD successfully")
    void testUpgradeLegacyKeys() throws Exception {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-upgrade-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Upgrade")
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String appSlug = "upgrade-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(owner.getId(), "Upgrade App", appSlug);

        // Fetch the generated active key for the new app from the repository directly (do NOT call
        // getActiveSigningKey yet)
        SigningKey signingKey =
                signingKeyRepository
                        .findByAppIdAndStatus(app.getId(), SigningKeyStatus.ACTIVE)
                        .orElseThrow();

        // Currently it was saved with v2. Decrypt it to get raw private key bytes
        String currentAssociatedData =
                SigningKeyServiceImpl.associatedDataFor(app.getId(), signingKey.getKid());
        byte[] rawPrivateKeyBytes =
                keyEncryptionService.decrypt(
                        signingKey.getPrivateKeyEncrypted(), currentAssociatedData);

        // Encrypt raw bytes in legacy format: AES/GCM without AAD and without "v2:" prefix
        byte[] keyBytes = Base64.getDecoder().decode(kekBase64.trim());
        SecretKey secretKey = new SecretKeySpec(keyBytes, "AES");
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(128, iv));
        byte[] ciphertext = cipher.doFinal(rawPrivateKeyBytes);

        byte[] combined =
                ByteBuffer.allocate(iv.length + ciphertext.length).put(iv).put(ciphertext).array();
        String legacyCiphertext = Base64.getEncoder().encodeToString(combined);

        // Save legacy format to repository
        signingKey.setPrivateKeyEncrypted(legacyCiphertext);
        signingKeyRepository.save(signingKey);

        // 2. Invoke upgradeLegacyKeys()
        int upgraded = signingKeyEncryptionUpgradeService.upgradeLegacyKeys();
        assertTrue(upgraded >= 1, "Expected at least 1 key to be upgraded");

        // 3. Confirm row starts with "v2:" and getActiveSigningKey works
        SigningKey reloaded = signingKeyRepository.findById(signingKey.getId()).orElseThrow();
        assertTrue(reloaded.getPrivateKeyEncrypted().startsWith("v2:"));

        RSAKey activeKey = signingKeyService.getActiveSigningKey(app.getId());
        assertNotNull(activeKey);
        assertEquals(signingKey.getKid(), activeKey.getKeyID());
        assertNotNull(activeKey.toPrivateKey());
    }
}
