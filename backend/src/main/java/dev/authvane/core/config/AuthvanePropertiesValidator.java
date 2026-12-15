package dev.authvane.core.config;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class AuthvanePropertiesValidator {

    private final AuthvaneProperties properties;
    private final Environment environment;

    @PostConstruct
    public void validate() {
        validateLoginLockout(properties.getSecurity().getLoginLockout());
        validateMailThrottle(properties.getSecurity().getMailThrottle());
        validateTurnstile(properties.getTurnstile());
        validateCleanup(properties.getCleanup());
        validateMfa(properties.getMfa());
        validateTokens(properties.getTokens());
        validateOidc(properties.getOidc());
        validateMail();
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
        requirePositive(
                cleanup.getMfaChallengeRetention(), "AUTHVANE_CLEANUP_MFA_CHALLENGE_RETENTION");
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

    private void validateMfa(AuthvaneProperties.Mfa mfa) {
        if (mfa.getPlatformPolicy() == null
                || !Set.of("OFF", "OPTIONAL", "REQUIRED").contains(mfa.getPlatformPolicy())) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_PLATFORM_POLICY must be one of OFF, OPTIONAL, or REQUIRED");
        }
        if (mfa.getPlatformIssuer() == null || mfa.getPlatformIssuer().isBlank()) {
            throw new IllegalArgumentException("AUTHVANE_MFA_PLATFORM_ISSUER must not be blank");
        }
        AuthvaneProperties.Totp totp = mfa.getTotp();
        if (totp.getAlgorithm() == null
                || !Set.of("SHA1", "SHA256", "SHA512").contains(totp.getAlgorithm())) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_TOTP_ALGORITHM must be one of SHA1, SHA256, or SHA512");
        }
        if (totp.getDigits() != 6 && totp.getDigits() != 8) {
            throw new IllegalArgumentException("AUTHVANE_MFA_TOTP_DIGITS must be 6 or 8");
        }
        if (!Duration.ofSeconds(30).equals(totp.getPeriod())
                && !Duration.ofSeconds(60).equals(totp.getPeriod())) {
            throw new IllegalArgumentException("AUTHVANE_MFA_TOTP_PERIOD must be 30s or 60s");
        }
        if (totp.getAllowedDriftSteps() < 0 || totp.getAllowedDriftSteps() > 2) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_TOTP_ALLOWED_DRIFT_STEPS must be between 0 and 2");
        }
        requirePositive(mfa.getChallengeTtl(), "AUTHVANE_MFA_CHALLENGE_TTL");
        requirePositive(mfa.getEnrollmentTtl(), "AUTHVANE_MFA_ENROLLMENT_TTL");
        if (mfa.getChallengeMaxAttempts() < 1) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_CHALLENGE_MAX_ATTEMPTS must be at least 1");
        }
        if (mfa.getRecoveryCodeCount() < 5 || mfa.getRecoveryCodeCount() > 20) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_RECOVERY_CODE_COUNT must be between 5 and 20");
        }
        if (mfa.getRecoveryCodeLength() < 8 || mfa.getRecoveryCodeLength() > 16) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MFA_RECOVERY_CODE_LENGTH must be between 8 and 16");
        }
    }

    private void validateTokens(AuthvaneProperties.Tokens tokens) {
        requirePositive(tokens.getIdTokenTtl(), "AUTHVANE_TOKENS_ID_TOKEN_TTL");
    }

    private void validateOidc(AuthvaneProperties.Oidc oidc) {
        requirePositive(oidc.getDiscoveryCacheMaxAge(), "AUTHVANE_OIDC_DISCOVERY_CACHE_MAX_AGE");
    }

    private void validateMail() {
        boolean smtpConfigured = StringUtils.hasText(environment.getProperty("spring.mail.host"));
        if (smtpConfigured && !StringUtils.hasText(properties.getMail().getFrom())) {
            throw new IllegalArgumentException(
                    "AUTHVANE_MAIL_FROM must be set when SPRING_MAIL_HOST is set");
        }
        if (!smtpConfigured
                && Boolean.TRUE.equals(
                        environment.getProperty("management.health.mail.enabled", Boolean.class))) {
            // Leaving the mail health indicator enabled without SMTP keeps health DOWN and causes
            // container restart loops
            throw new IllegalArgumentException(
                    "MANAGEMENT_HEALTH_MAIL_ENABLED must be false when SPRING_MAIL_HOST is empty");
        }
    }

    private void requirePositive(Duration value, String envVarName) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(envVarName + " must be a positive duration");
        }
    }
}
