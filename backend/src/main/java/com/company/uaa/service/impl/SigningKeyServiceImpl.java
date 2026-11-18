package com.company.uaa.service.crypto.impl;

import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.SigningKeyStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.crypto.KeyEncryptionService;
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.service.support.AfterCommit;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SigningKeyServiceImpl implements SigningKeyService {

    public static final Duration ACTIVE_KEY_CACHE_TTL = Duration.ofMinutes(5);
    private static final Duration FORCED_RELOAD_MIN_INTERVAL = Duration.ofSeconds(10);

    private final SigningKeyRepository signingKeyRepository;
    private final AppRepository appRepository;
    private final KeyEncryptionService keyEncryptionService;
    private final AuditEventService auditEventService;
    private final Clock clock;

    private final Cache<String, RSAKey> activeKeyCache =
            Caffeine.newBuilder().expireAfterWrite(ACTIVE_KEY_CACHE_TTL).maximumSize(1000).build();

    private final Cache<String, List<RSAKey>> publishedKeysCache =
            Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofSeconds(60))
                    .maximumSize(1_000)
                    .build();

    private final Cache<String, Instant> lastForcedReload =
            Caffeine.newBuilder()
                    .expireAfterWrite(FORCED_RELOAD_MIN_INTERVAL)
                    .maximumSize(1_000)
                    .build();

    /**
     * Creates and saves a new ACTIVE 2048-bit RSA signing key for the given app (or platform if
     * null).
     */
    @Transactional
    public SigningKey createActiveKey(UUID appIdOrNull) {
        String cacheKey = cacheKeyOf(appIdOrNull);
        activeKeyCache.invalidate(cacheKey);

        try {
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
                            .privateKey(priv)
                            .keyUse(KeyUse.SIGNATURE)
                            .algorithm(JWSAlgorithm.RS256)
                            .keyID(kid)
                            .build();

            String publicJwkJson = fullJwk.toPublicJWK().toJSONString();
            String encryptedPrivateKey =
                    keyEncryptionService.encrypt(
                            priv.getEncoded(), associatedDataFor(appIdOrNull, kid));

            App app = null;
            if (appIdOrNull != null) {
                app =
                        appRepository
                                .findById(appIdOrNull)
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        "App not found: " + appIdOrNull));
            }

            SigningKey signingKey =
                    SigningKey.builder()
                            .app(app)
                            .kid(kid)
                            .algorithm("RS256")
                            .publicKey(publicJwkJson)
                            .privateKeyEncrypted(encryptedPrivateKey)
                            .status(SigningKeyStatus.ACTIVE)
                            .activatedAt(clock.instant())
                            .build();

            SigningKey saved = signingKeyRepository.saveAndFlush(signingKey);
            log.info("Created new active signing key with kid={} for {}", kid, cacheKey);
            AfterCommit.run(() -> evictCaches(appIdOrNull));
            return saved;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate and store RSA signing key", e);
        }
    }

    /**
     * Gets the decrypted full active RSAKey (including private key) for token signing. Results are
     * cached for 5 minutes.
     */
    @Transactional(readOnly = true)
    public RSAKey getActiveSigningKey(UUID appIdOrNull) {
        String cacheKey = cacheKeyOf(appIdOrNull);
        RSAKey cached = activeKeyCache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }

        SigningKey entity =
                (appIdOrNull != null
                                ? signingKeyRepository.findByAppIdAndStatus(
                                        appIdOrNull, SigningKeyStatus.ACTIVE)
                                : signingKeyRepository.findByAppIdIsNullAndStatus(
                                        SigningKeyStatus.ACTIVE))
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "No active signing key found for " + cacheKey));

        RSAKey reconstituted = reconstituteRsaKey(entity);
        activeKeyCache.put(cacheKey, reconstituted);
        return reconstituted;
    }

    /** Returns all published (ACTIVE and RETIRING) public keys for JWKS serving. */
    @Transactional(readOnly = true)
    public List<RSAKey> getPublishedKeys(UUID appIdOrNull) {
        return publishedKeysCache.get(
                cacheKeyOf(appIdOrNull), key -> loadPublishedKeys(appIdOrNull));
    }

    /**
     * Bypasses the published key cache when a token carries a kid that this instance has not seen
     * yet, for example right after another instance rotated the key. Forced reloads are limited to
     * one per scope per FORCED_RELOAD_MIN_INTERVAL so that forged kids cannot hammer the database.
     */
    @Transactional(readOnly = true)
    public List<RSAKey> reloadPublishedKeys(UUID appIdOrNull) {
        String cacheKey = cacheKeyOf(appIdOrNull);
        if (lastForcedReload.asMap().putIfAbsent(cacheKey, clock.instant()) != null) {
            return getPublishedKeys(appIdOrNull);
        }
        List<RSAKey> fresh = loadPublishedKeys(appIdOrNull);
        publishedKeysCache.put(cacheKey, fresh);
        return fresh;
    }

    private List<RSAKey> loadPublishedKeys(UUID appIdOrNull) {
        List<SigningKeyStatus> statuses =
                List.of(SigningKeyStatus.ACTIVE, SigningKeyStatus.RETIRING);
        List<SigningKey> entities =
                appIdOrNull != null
                        ? signingKeyRepository.findByAppIdAndStatusIn(appIdOrNull, statuses)
                        : signingKeyRepository.findByAppIdIsNullAndStatusIn(statuses);

        List<RSAKey> published = new ArrayList<>();
        for (SigningKey sk : entities) {
            try {
                RSAKey parsed = RSAKey.parse(sk.getPublicKey());
                published.add(parsed.toPublicJWK());
            } catch (Exception e) {
                log.error("Failed to parse stored public JWK for kid={}", sk.getKid(), e);
            }
        }
        return published;
    }

    public void evictCaches(UUID appIdOrNull) {
        String cacheKey = cacheKeyOf(appIdOrNull);
        activeKeyCache.invalidate(cacheKey);
        publishedKeysCache.invalidate(cacheKey);
        lastForcedReload.invalidate(cacheKey);
    }

    /**
     * Rotates signing keys: marks the current ACTIVE key as RETIRING, then generates a new ACTIVE
     * key. Records a SIGNING_KEY_ROTATED audit event.
     */
    @Transactional
    public SigningKey rotate(UUID appIdOrNull) {
        String cacheKey = cacheKeyOf(appIdOrNull);
        activeKeyCache.invalidate(cacheKey);

        Optional<SigningKey> currentActive =
                appIdOrNull != null
                        ? signingKeyRepository.findByAppIdAndStatus(
                                appIdOrNull, SigningKeyStatus.ACTIVE)
                        : signingKeyRepository.findByAppIdIsNullAndStatus(SigningKeyStatus.ACTIVE);

        if (currentActive.isPresent()) {
            SigningKey oldKey = currentActive.get();
            oldKey.setStatus(SigningKeyStatus.RETIRING);
            signingKeyRepository.saveAndFlush(oldKey);
            log.info(
                    "Transitioned active key kid={} to RETIRING for {}", oldKey.getKid(), cacheKey);
        }

        SigningKey newKey = createActiveKey(appIdOrNull);

        Map<String, Object> details = new HashMap<>();
        details.put("kid", newKey.getKid());
        details.put(
                "previousKeyId",
                currentActive.map(SigningKey::getId).map(UUID::toString).orElse("none"));
        details.put("previousKid", currentActive.map(SigningKey::getKid).orElse("none"));

        auditEventService.record(
                appIdOrNull,
                null,
                AuditEventType.SIGNING_KEY_ROTATED,
                AuditTargetType.SIGNING_KEY,
                newKey.getId(),
                details);

        AfterCommit.run(() -> evictCaches(appIdOrNull));

        return newKey;
    }

    public static String associatedDataFor(UUID appIdOrNull, String kid) {
        return "signing-key|"
                + (appIdOrNull != null ? appIdOrNull.toString() : "platform")
                + "|"
                + kid;
    }

    private RSAKey reconstituteRsaKey(SigningKey entity) {
        try {
            RSAKey publicJwk = RSAKey.parse(entity.getPublicKey());
            UUID appIdOrNull = entity.getApp() != null ? entity.getApp().getId() : null;
            byte[] decryptedPrivateKeyBytes =
                    keyEncryptionService.decrypt(
                            entity.getPrivateKeyEncrypted(),
                            associatedDataFor(appIdOrNull, entity.getKid()));

            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decryptedPrivateKeyBytes);
            RSAPrivateKey privKey = (RSAPrivateKey) keyFactory.generatePrivate(spec);

            return new RSAKey.Builder(publicJwk).privateKey(privKey).build();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to reconstitute RSAKey from database record kid=" + entity.getKid(), e);
        }
    }

    private String cacheKeyOf(UUID appIdOrNull) {
        return appIdOrNull != null ? appIdOrNull.toString() : "PLATFORM";
    }
}
