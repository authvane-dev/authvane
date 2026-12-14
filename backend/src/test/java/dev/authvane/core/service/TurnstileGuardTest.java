package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.App;
import dev.authvane.core.model.TurnstileAction;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.impl.TurnstileGuardServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TurnstileGuardTest {

    @Mock private TurnstileVerifier verifier;
    @Mock private AppRepository appRepository;
    @Mock private KeyEncryptionService keyEncryptionService;

    private AuthvaneProperties properties;
    private SimpleMeterRegistry meterRegistry;
    private TurnstileGuardServiceImpl guard;

    @BeforeEach
    void setUp() {
        properties = new AuthvaneProperties();
        meterRegistry = new SimpleMeterRegistry();
        guard =
                new TurnstileGuardServiceImpl(
                        verifier, appRepository, keyEncryptionService, properties, meterRegistry);
    }

    @Test
    @DisplayName("Platform skips when instance secret is empty")
    void platformSkipsWhenSecretEmpty() {
        guard.verifyPlatform(TurnstileAction.LOGIN, null, "127.0.0.1");

        verifyNoInteractions(verifier);
        assertEquals(
                1.0,
                meterRegistry
                        .counter(
                                "authvane.turnstile.verifications",
                                "scope",
                                "platform",
                                "result",
                                "skipped")
                        .count());
    }

    @Test
    @DisplayName(
            "Platform enforces action match and rejects missing, failed, or mismatched-action tokens")
    void platformEnforcesTokenAndAction() {
        properties.getTurnstile().setSecretKey("inst-secret");

        // Missing token
        ApiException missingEx =
                assertThrows(
                        ApiException.class,
                        () -> guard.verifyPlatform(TurnstileAction.LOGIN, "  ", "127.0.0.1"));
        assertEquals(ErrorCode.TURNSTILE_FAILED, missingEx.getErrorCode());

        // Wrong action
        when(verifier.verify("inst-secret", "tok-signup", "127.0.0.1"))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, "signup", List.of()));
        ApiException wrongActionEx =
                assertThrows(
                        ApiException.class,
                        () ->
                                guard.verifyPlatform(
                                        TurnstileAction.LOGIN, "tok-signup", "127.0.0.1"));
        assertEquals(ErrorCode.TURNSTILE_FAILED, wrongActionEx.getErrorCode());

        // Valid token and matching action
        when(verifier.verify("inst-secret", "tok-login", "127.0.0.1"))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, "login", List.of()));
        assertDoesNotThrow(
                () -> guard.verifyPlatform(TurnstileAction.LOGIN, "tok-login", "127.0.0.1"));
        assertEquals(
                1.0,
                meterRegistry
                        .counter(
                                "authvane.turnstile.verifications",
                                "scope",
                                "platform",
                                "result",
                                "passed")
                        .count());
    }

    @Test
    @DisplayName("Fail-closed rejects transport error; fail-open allows transport error")
    void failClosedAndFailOpen() {
        properties.getTurnstile().setSecretKey("inst-secret");
        when(verifier.verify("inst-secret", "tok", "127.0.0.1"))
                .thenReturn(TurnstileVerifier.VerificationResult.error());

        // Default fail-closed
        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> guard.verifyPlatform(TurnstileAction.LOGIN, "tok", "127.0.0.1"));
        assertEquals(ErrorCode.TURNSTILE_FAILED, ex.getErrorCode());

        // Fail-open enabled
        properties.getTurnstile().setFailOpen(true);
        assertDoesNotThrow(() -> guard.verifyPlatform(TurnstileAction.LOGIN, "tok", "127.0.0.1"));
        assertEquals(
                2.0,
                meterRegistry
                        .counter(
                                "authvane.turnstile.verifications",
                                "scope",
                                "platform",
                                "result",
                                "error")
                        .count());
    }

    @Test
    @DisplayName(
            "Console client uses instance secret when set; falls back to app secret when instance secret is empty")
    void consoleClientKeySelectionAndBypassProtection() {
        UUID appId = UUID.randomUUID();
        App app =
                App.builder()
                        .id(appId)
                        .slug("my-app")
                        .turnstileSiteKey("app-site")
                        .turnstileSecretKeyEncrypted("enc-app-secret")
                        .build();

        // 1. Console client with instance secret set -> uses instance secret & checks action
        properties.getTurnstile().setSecretKey("inst-secret");
        when(verifier.verify("inst-secret", "console-tok", "127.0.0.1"))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, "login", List.of()));

        guard.verifyApp(
                "my-app",
                ConsoleClients.forApp("my-app"),
                TurnstileAction.LOGIN,
                "console-tok",
                "127.0.0.1");
        verify(verifier).verify("inst-secret", "console-tok", "127.0.0.1");
        verifyNoInteractions(appRepository);

        // 2. Console client named while instance secret is empty and app has keys -> uses app
        // secret!
        properties.getTurnstile().setSecretKey("");
        when(appRepository.findBySlug("my-app")).thenReturn(Optional.of(app));
        when(keyEncryptionService.decrypt("enc-app-secret", "app-turnstile:" + appId))
                .thenReturn("app-secret".getBytes(StandardCharsets.UTF_8));
        when(verifier.verify("app-secret", "app-tok", "127.0.0.1"))
                .thenReturn(TurnstileVerifier.VerificationResult.of(true, null, List.of()));

        guard.verifyApp(
                "my-app",
                ConsoleClients.forApp("my-app"),
                TurnstileAction.LOGIN,
                "app-tok",
                "127.0.0.1");
        verify(verifier).verify("app-secret", "app-tok", "127.0.0.1");
    }

    @Test
    @DisplayName("Non-console client uses app secret without checking action")
    void nonConsoleClientUsesAppSecretWithoutActionCheck() {
        UUID appId = UUID.randomUUID();
        App app =
                App.builder()
                        .id(appId)
                        .slug("my-app")
                        .turnstileSiteKey("app-site")
                        .turnstileSecretKeyEncrypted("enc-app-secret")
                        .build();
        properties.getTurnstile().setSecretKey("inst-secret");
        when(appRepository.findBySlug("my-app")).thenReturn(Optional.of(app));
        when(keyEncryptionService.decrypt("enc-app-secret", "app-turnstile:" + appId))
                .thenReturn("app-secret".getBytes(StandardCharsets.UTF_8));
        when(verifier.verify("app-secret", "tok", "127.0.0.1"))
                .thenReturn(
                        TurnstileVerifier.VerificationResult.of(true, "other-action", List.of()));

        assertDoesNotThrow(
                () ->
                        guard.verifyApp(
                                "my-app",
                                "custom-client",
                                TurnstileAction.LOGIN,
                                "tok",
                                "127.0.0.1"));
        verify(verifier).verify("app-secret", "tok", "127.0.0.1");
    }
}
