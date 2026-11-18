package com.company.uaa.service.crypto;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.SigningKeyStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.support.IntegrationTest;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class PublishedKeyReloadTest {

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private KeyEncryptionService keyEncryptionService;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    private SigningKey createRawActiveKey(App app) throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        RSAPublicKey pub = (RSAPublicKey) kp.getPublic();
        RSAPrivateKey priv = (RSAPrivateKey) kp.getPrivate();

        RSAKey rsaKeyNoKid =
                new RSAKey.Builder(pub)
                        .keyUse(KeyUse.SIGNATURE)
                        .algorithm(JWSAlgorithm.RS256)
                        .build();

        String kid = rsaKeyNoKid.computeThumbprint().toString();
        RSAKey fullJwk =
                new RSAKey.Builder(pub)
                        .keyUse(KeyUse.SIGNATURE)
                        .algorithm(JWSAlgorithm.RS256)
                        .keyID(kid)
                        .build();
        String encryptedPriv =
                keyEncryptionService.encrypt(
                        priv.getEncoded(),
                        app != null
                                ? "signing_key:" + app.getId() + ":" + kid
                                : "signing_key:platform:" + kid);

        return signingKeyRepository.saveAndFlush(
                SigningKey.builder()
                        .app(app)
                        .kid(kid)
                        .publicKey(fullJwk.toPublicJWK().toJSONString())
                        .privateKeyEncrypted(encryptedPriv)
                        .status(SigningKeyStatus.ACTIVE)
                        .activatedAt(java.time.Instant.now())
                        .build());
    }

    @Test
    @DisplayName("1. Reload picks up key created behind the cache")
    void reloadPicksUpKeyCreatedBehindTheCache() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .name("Reload App")
                                .slug("reload-app-" + UUID.randomUUID())
                                .status(AppStatus.ACTIVE)
                                .build());

        SigningKey initialKey = signingKeyService.createActiveKey(app.getId());

        // Fill publishedKeysCache
        List<RSAKey> initialPublished = signingKeyService.getPublishedKeys(app.getId());
        List<String> initialKids = initialPublished.stream().map(RSAKey::getKeyID).toList();
        assertTrue(initialKids.contains(initialKey.getKid()));

        // Simulate another instance rotating the key directly behind the cache in a separate
        // transaction
        transactionTemplate.execute(
                status -> {
                    SigningKey reloadedKey =
                            signingKeyRepository.findById(initialKey.getId()).orElseThrow();
                    reloadedKey.setStatus(SigningKeyStatus.RETIRING);
                    signingKeyRepository.saveAndFlush(reloadedKey);
                    try {
                        createRawActiveKey(app);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                    return null;
                });

        SigningKey rawNewKey =
                signingKeyRepository
                        .findByAppIdAndStatus(app.getId(), SigningKeyStatus.ACTIVE)
                        .orElseThrow();

        // Cached view does not have new kid yet
        List<RSAKey> stillCached = signingKeyService.getPublishedKeys(app.getId());
        List<String> stillCachedKids = stillCached.stream().map(RSAKey::getKeyID).toList();
        assertFalse(stillCachedKids.contains(rawNewKey.getKid()));

        // reloadPublishedKeys bypasses cache and picks up the new kid
        List<RSAKey> reloaded = signingKeyService.reloadPublishedKeys(app.getId());
        List<String> reloadedKids = reloaded.stream().map(RSAKey::getKeyID).toList();
        assertTrue(reloadedKids.contains(rawNewKey.getKid()));

        // subsequent getPublishedKeys now has the fresh key
        List<RSAKey> afterReload = signingKeyService.getPublishedKeys(app.getId());
        List<String> afterReloadKids = afterReload.stream().map(RSAKey::getKeyID).toList();
        assertTrue(afterReloadKids.contains(rawNewKey.getKid()));
    }

    @Test
    @DisplayName("2. Forced reload is throttled within 10 seconds")
    void forcedReloadIsThrottled() throws Exception {
        App app =
                appRepository.save(
                        App.builder()
                                .name("Throttle App")
                                .slug("throttle-app-" + UUID.randomUUID())
                                .status(AppStatus.ACTIVE)
                                .build());

        SigningKey initialKey = signingKeyService.createActiveKey(app.getId());

        // First reload forces DB load
        signingKeyService.reloadPublishedKeys(app.getId());

        // Retire initial key and immediately add a new ACTIVE key directly in DB behind cache
        initialKey.setStatus(SigningKeyStatus.RETIRING);
        signingKeyRepository.saveAndFlush(initialKey);

        SigningKey secondRawKey = createRawActiveKey(app);

        // Second reload within 10 seconds is throttled and returns cache
        List<RSAKey> throttled = signingKeyService.reloadPublishedKeys(app.getId());
        List<String> throttledKids = throttled.stream().map(RSAKey::getKeyID).toList();
        assertFalse(
                throttledKids.contains(secondRawKey.getKid()),
                "Second reload within interval should be throttled and return cache");
    }
}
