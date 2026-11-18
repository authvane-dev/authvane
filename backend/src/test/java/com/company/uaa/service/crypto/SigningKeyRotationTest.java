package com.company.uaa.service.crypto;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.SigningKey;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.SigningKeyStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.SigningKeyRepository;
import com.company.uaa.service.cleanup.SigningKeyRetirementService;
import com.company.uaa.service.cleanup.impl.SigningKeyRetirementServiceImpl;
import com.company.uaa.support.IntegrationTest;
import com.company.uaa.support.MutableClock;
import com.nimbusds.jose.jwk.RSAKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class SigningKeyRotationTest {

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private UaaProperties uaaProperties;

    @Autowired
    private com.company.uaa.service.cleanup.ScheduledJobLockService scheduledJobLockService;

    @Test
    @DisplayName(
            "Rotation transitions current key to RETIRING, creates new ACTIVE key, and publishes both")
    void testRotationPublishesBothActiveAndRetiring() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("rot-app-" + UUID.randomUUID())
                                .name("Rotation App")
                                .status(AppStatus.ACTIVE)
                                .build());

        // Create initial active key
        SigningKey initialKey = signingKeyService.createActiveKey(app.getId());
        assertEquals(SigningKeyStatus.ACTIVE, initialKey.getStatus());

        // Rotate
        SigningKey newKey = signingKeyService.rotate(app.getId());
        assertEquals(SigningKeyStatus.ACTIVE, newKey.getStatus());
        assertNotEquals(initialKey.getKid(), newKey.getKid());

        // Check DB statuses
        SigningKey oldKeyReloaded = signingKeyRepository.findById(initialKey.getId()).orElseThrow();
        assertEquals(SigningKeyStatus.RETIRING, oldKeyReloaded.getStatus());

        // Both are published
        List<RSAKey> published = signingKeyService.getPublishedKeys(app.getId());
        assertEquals(2, published.size());
        List<String> publishedKids = published.stream().map(RSAKey::getKeyID).toList();
        assertTrue(publishedKids.contains(initialKey.getKid()));
        assertTrue(publishedKids.contains(newKey.getKid()));
    }

    @Test
    @DisplayName(
            "Advancing clock past grace period transitions RETIRING key to RETIRED and removes it from published keys")
    void testRetirementJobRetiresKeyAfterGracePeriod() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("retire-app-" + UUID.randomUUID())
                                .name("Retire App")
                                .status(AppStatus.ACTIVE)
                                .build());

        SigningKey initialKey = signingKeyService.createActiveKey(app.getId());
        SigningKey replacementKey = signingKeyService.rotate(app.getId());

        MutableClock mutableClock = new MutableClock(Instant.now());
        SigningKeyRetirementService retirementJob =
                new SigningKeyRetirementServiceImpl(
                        signingKeyRepository,
                        signingKeyService,
                        uaaProperties,
                        mutableClock,
                        scheduledJobLockService);

        // Right after rotation, retirement should not retire the key yet (grace period is 10m TTL +
        // 5m active key cache + 5m skew = 20m)
        int retiredCount = retirementJob.retireEligibleKeys();
        assertEquals(0, retiredCount);

        SigningKey stillRetiring = signingKeyRepository.findById(initialKey.getId()).orElseThrow();
        assertEquals(SigningKeyStatus.RETIRING, stillRetiring.getStatus());

        // Advance clock by 21 minutes
        mutableClock.advance(Duration.ofMinutes(21));

        // Now run retirement job
        retiredCount = retirementJob.retireEligibleKeys();
        assertTrue(retiredCount >= 1);

        SigningKey retiredKey = signingKeyRepository.findById(initialKey.getId()).orElseThrow();
        assertEquals(SigningKeyStatus.RETIRED, retiredKey.getStatus());
        assertNotNull(retiredKey.getRetiredAt());

        // Published keys should now contain only the active key
        List<RSAKey> publishedAfterRetirement = signingKeyService.getPublishedKeys(app.getId());
        assertEquals(1, publishedAfterRetirement.size());
        assertEquals(replacementKey.getKid(), publishedAfterRetirement.get(0).getKeyID());
    }

    @Test
    @DisplayName("Rotation publishes new key immediately (evicts publishedKeysCache)")
    void rotationPublishesNewKeyImmediately() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("rot-imm-" + UUID.randomUUID())
                                .name("Rotation Immediate App")
                                .status(AppStatus.ACTIVE)
                                .build());

        SigningKey initialKey = signingKeyService.createActiveKey(app.getId());
        List<RSAKey> initialPublished = signingKeyService.getPublishedKeys(app.getId());
        assertEquals(1, initialPublished.size());
        assertEquals(initialKey.getKid(), initialPublished.get(0).getKeyID());

        SigningKey newKey = signingKeyService.rotate(app.getId());

        List<RSAKey> publishedAfterRotation = signingKeyService.getPublishedKeys(app.getId());
        List<String> kids = publishedAfterRotation.stream().map(RSAKey::getKeyID).toList();
        assertTrue(kids.contains(newKey.getKid()));
        assertTrue(kids.contains(initialKey.getKid()));
    }
}
