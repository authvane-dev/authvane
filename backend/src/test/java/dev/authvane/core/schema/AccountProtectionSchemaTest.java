package dev.authvane.core.schema;

import static org.junit.jupiter.api.Assertions.*;

import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.MailThrottleEvent;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.MailThrottleEventRepository;
import dev.authvane.core.support.IntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class AccountProtectionSchemaTest {

    @Autowired private AppRepository appRepository;
    @Autowired private MailThrottleEventRepository mailThrottleEventRepository;

    @Test
    @DisplayName("App enforces Turnstile keys are either both set or both null")
    void appTurnstileKeysCheckConstraint() {
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        appRepository.saveAndFlush(
                                App.builder()
                                        .slug(
                                                "ts-only-site-"
                                                        + UUID.randomUUID()
                                                                .toString()
                                                                .substring(0, 8))
                                        .name("Only Site Key")
                                        .status(AppStatus.ACTIVE)
                                        .turnstileSiteKey("1x00000000000000000000AA")
                                        .build()));

        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        appRepository.saveAndFlush(
                                App.builder()
                                        .slug(
                                                "ts-only-secret-"
                                                        + UUID.randomUUID()
                                                                .toString()
                                                                .substring(0, 8))
                                        .name("Only Secret Key")
                                        .status(AppStatus.ACTIVE)
                                        .turnstileSecretKeyEncrypted("encrypted-secret")
                                        .build()));

        App bothSet =
                appRepository.saveAndFlush(
                        App.builder()
                                .slug("ts-both-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Both Keys")
                                .status(AppStatus.ACTIVE)
                                .turnstileSiteKey("1x00000000000000000000AA")
                                .turnstileSecretKeyEncrypted("encrypted-secret")
                                .build());
        assertNotNull(bothSet.getId());
        assertEquals("1x00000000000000000000AA", bothSet.getTurnstileSiteKey());
        assertEquals("encrypted-secret", bothSet.getTurnstileSecretKeyEncrypted());
    }

    @Test
    @DisplayName("MailThrottleEvent persists 64-char hash and counts by key and createdAt")
    void mailThrottleEventPersistence() {
        String key = "a".repeat(64);
        Instant now = Instant.now();
        MailThrottleEvent saved =
                mailThrottleEventRepository.saveAndFlush(
                        MailThrottleEvent.builder().throttleKey(key).createdAt(now).build());

        assertNotNull(saved.getId());
        assertEquals(
                1L,
                mailThrottleEventRepository.countByThrottleKeyAndCreatedAtAfter(
                        key, now.minusSeconds(60)));
    }
}
