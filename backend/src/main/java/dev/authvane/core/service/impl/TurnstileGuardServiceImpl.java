package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.App;
import dev.authvane.core.model.TurnstileAction;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.service.ConsoleClients;
import dev.authvane.core.service.KeyEncryptionService;
import dev.authvane.core.service.TurnstileGuardService;
import dev.authvane.core.service.TurnstileVerifier;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TurnstileGuardServiceImpl implements TurnstileGuardService {

    public static final String FAILED_MESSAGE = "Bot verification failed. Please try again.";

    private final TurnstileVerifier turnstileVerifier;
    private final AppRepository appRepository;
    private final KeyEncryptionService keyEncryptionService;
    private final AuthvaneProperties authvaneProperties;
    private final MeterRegistry meterRegistry;

    @PostConstruct
    void logStartupStatus() {
        if (trimToNull(authvaneProperties.getTurnstile().getSecretKey()) == null) {
            log.warn(
                    "AUTHVANE_TURNSTILE_SECRET_KEY is not configured; Turnstile bot verification is disabled for platform and console forms.");
        }
    }

    @Override
    public void verifyPlatform(TurnstileAction action, String token, String remoteIp) {
        String instanceSecret = trimToNull(authvaneProperties.getTurnstile().getSecretKey());
        if (instanceSecret == null) {
            recordMetric("platform", "skipped");
            return;
        }
        enforce(instanceSecret, "platform", true, action, token, remoteIp);
    }

    @Override
    public void verifyApp(
            String appSlug,
            String clientId,
            TurnstileAction action,
            String token,
            String remoteIp) {
        boolean isConsoleClient =
                clientId != null && ConsoleClients.forApp(appSlug).equals(clientId);
        String instanceSecret = trimToNull(authvaneProperties.getTurnstile().getSecretKey());

        if (isConsoleClient && instanceSecret != null) {
            enforce(instanceSecret, "console", true, action, token, remoteIp);
            return;
        }

        // Naming the console client must not bypass app keys if instance secret is empty
        Optional<String> appSecret = resolveAppSecret(appSlug);
        if (appSecret.isPresent()) {
            enforce(appSecret.get(), "app", false, action, token, remoteIp);
            return;
        }

        recordMetric(isConsoleClient ? "console" : "app", "skipped");
    }

    private void enforce(
            String secretKey,
            String scope,
            boolean checkAction,
            TurnstileAction expectedAction,
            String token,
            String remoteIp) {
        if (token == null || token.isBlank()) {
            recordMetric(scope, "failed");
            throw new ApiException(ErrorCode.TURNSTILE_FAILED, FAILED_MESSAGE);
        }

        TurnstileVerifier.VerificationResult result =
                turnstileVerifier.verify(secretKey, token, remoteIp);

        if (result.transportError()) {
            recordMetric(scope, "error");
            if (authvaneProperties.getTurnstile().isFailOpen()) {
                log.warn(
                        "Turnstile verification errored for scope={} action={}; allowing request because fail-open is enabled",
                        scope,
                        expectedAction.value());
                return;
            }
            throw new ApiException(ErrorCode.TURNSTILE_FAILED, FAILED_MESSAGE);
        }

        boolean actionValid = !checkAction || expectedAction.value().equals(result.action());
        if (result.success() && actionValid) {
            recordMetric(scope, "passed");
            return;
        }

        recordMetric(scope, "failed");
        throw new ApiException(ErrorCode.TURNSTILE_FAILED, FAILED_MESSAGE);
    }

    private Optional<String> resolveAppSecret(String appSlug) {
        if (appSlug == null || appSlug.isBlank()) {
            return Optional.empty();
        }
        Optional<App> appOpt = appRepository.findBySlug(appSlug);
        if (appOpt.isEmpty()) {
            return Optional.empty();
        }
        App app = appOpt.get();
        String encrypted = app.getTurnstileSecretKeyEncrypted();
        if (encrypted == null || encrypted.isBlank()) {
            return Optional.empty();
        }
        byte[] decrypted =
                keyEncryptionService.decrypt(encrypted, associatedDataForApp(app.getId()));
        return Optional.of(new String(decrypted, StandardCharsets.UTF_8));
    }

    public static String associatedDataForApp(UUID appId) {
        return "app-turnstile:" + appId;
    }

    private void recordMetric(String scope, String result) {
        meterRegistry
                .counter("authvane.turnstile.verifications", "scope", scope, "result", result)
                .increment();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
