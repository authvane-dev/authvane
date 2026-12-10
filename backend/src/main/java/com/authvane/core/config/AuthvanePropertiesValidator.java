package com.authvane.core.config;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthvanePropertiesValidator {

    private final AuthvaneProperties properties;

    @PostConstruct
    public void validate() {
        validateLoginLockout(properties.getSecurity().getLoginLockout());
        validateMailThrottle(properties.getSecurity().getMailThrottle());
        validateTurnstile(properties.getTurnstile());
        validateCleanup(properties.getCleanup());
    }

    private void validateLoginLockout(AuthvaneProperties.LoginLockout lockout) {
        if (lockout.getMaxFailedAttempts() < 3) {
            throw new IllegalArgumentException(
                    "AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_FAILED_ATTEMPTS must be at least 3");
        }
        requirePositive(
                lockout.getFailureWindow(), "AUTHVANE_SECURITY_LOGIN_LOCKOUT_FAILURE_WINDOW");
        requirePositive(lockout.getBaseDuration(), "AUTHVANE_SECURITY_LOGIN_LOCKOUT_BASE_DURATION");
        requirePositive(lockout.getMaxDuration(), "AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_DURATION");
        if (lockout.getMaxDuration().compareTo(lockout.getBaseDuration()) < 0) {
            throw new IllegalArgumentException(
                    "AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_DURATION must be greater than or equal to AUTHVANE_SECURITY_LOGIN_LOCKOUT_BASE_DURATION");
        }
    }

    private void validateMailThrottle(AuthvaneProperties.MailThrottle throttle) {
        if (throttle.getMaxPerRecipient() < 1) {
            throw new IllegalArgumentException(
                    "AUTHVANE_SECURITY_MAIL_THROTTLE_MAX_PER_RECIPIENT must be at least 1");
        }
        requirePositive(throttle.getWindow(), "AUTHVANE_SECURITY_MAIL_THROTTLE_WINDOW");
        requirePositive(throttle.getRetention(), "AUTHVANE_SECURITY_MAIL_THROTTLE_RETENTION");
        if (throttle.getRetention().compareTo(throttle.getWindow()) < 0) {
            throw new IllegalArgumentException(
                    "AUTHVANE_SECURITY_MAIL_THROTTLE_RETENTION must be greater than or equal to AUTHVANE_SECURITY_MAIL_THROTTLE_WINDOW");
        }
    }

    private void validateTurnstile(AuthvaneProperties.Turnstile turnstile) {
        String rawUrl = turnstile.getSiteverifyUrl();
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "AUTHVANE_TURNSTILE_SITEVERIFY_URL must be a valid https URL");
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().isBlank()) {
                throw new IllegalArgumentException(
                        "AUTHVANE_TURNSTILE_SITEVERIFY_URL must use the https scheme and include a host");
            }
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null
                    && e.getMessage().contains("AUTHVANE_TURNSTILE_SITEVERIFY_URL")) {
                throw e;
            }
            throw new IllegalArgumentException(
                    "AUTHVANE_TURNSTILE_SITEVERIFY_URL must be a valid https URL", e);
        }
        requirePositive(turnstile.getConnectTimeout(), "AUTHVANE_TURNSTILE_CONNECT_TIMEOUT");
        requirePositive(turnstile.getReadTimeout(), "AUTHVANE_TURNSTILE_READ_TIMEOUT");
    }

    private void validateCleanup(AuthvaneProperties.Cleanup cleanup) {
        requirePositive(
                cleanup.getExpiredTokenRetention(), "AUTHVANE_CLEANUP_EXPIRED_TOKEN_RETENTION");
        requirePositive(
                cleanup.getFederatedAttemptRetention(),
                "AUTHVANE_CLEANUP_FEDERATED_ATTEMPT_RETENTION");
        requirePositive(cleanup.getFailedMailRetention(), "AUTHVANE_CLEANUP_FAILED_MAIL_RETENTION");
        if (cleanup.getBatchSize() < 100) {
            throw new IllegalArgumentException("AUTHVANE_CLEANUP_BATCH_SIZE must be at least 100");
        }
        if (cleanup.getCron() == null
                || cleanup.getCron().isBlank()
                || !CronExpression.isValidExpression(cleanup.getCron())) {
            throw new IllegalArgumentException(
                    "AUTHVANE_CLEANUP_CRON must be a valid Spring cron expression");
        }
    }

    private void requirePositive(Duration value, String envVarName) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(envVarName + " must be a positive duration");
        }
    }
}
