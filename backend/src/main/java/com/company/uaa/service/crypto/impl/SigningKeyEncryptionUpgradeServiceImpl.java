package com.company.uaa.service.crypto.impl;

import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.crypto.KeyEncryptionService;
import com.company.uaa.service.crypto.SigningKeyEncryptionUpgradeService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Order(5)
@RequiredArgsConstructor
public class SigningKeyEncryptionUpgradeServiceImpl
        implements SigningKeyEncryptionUpgradeService, ApplicationRunner {

    private final SigningKeyRepository signingKeyRepository;
    private final KeyEncryptionService keyEncryptionService;

    @Override
    public void run(ApplicationArguments args) {
        int upgraded = upgradeLegacyKeys();
        if (upgraded > 0) {
            log.info("Upgraded {} signing keys to the v2 encryption format", upgraded);
        }
    }

    @Transactional
    public int upgradeLegacyKeys() {
        List<SigningKey> legacyKeys = signingKeyRepository.findByPrivateKeyEncryptedNotLike("v2:%");
        for (SigningKey key : legacyKeys) {
            UUID appIdOrNull = key.getApp() != null ? key.getApp().getId() : null;
            String associatedData =
                    SigningKeyServiceImpl.associatedDataFor(appIdOrNull, key.getKid());
            byte[] plaintext =
                    keyEncryptionService.decrypt(key.getPrivateKeyEncrypted(), associatedData);
            key.setPrivateKeyEncrypted(keyEncryptionService.encrypt(plaintext, associatedData));
        }
        signingKeyRepository.saveAll(legacyKeys);
        return legacyKeys.size();
    }
}
