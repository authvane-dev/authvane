package dev.authvane.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AuthvanePropertiesValidationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(TestConfig.class, AuthvanePropertiesValidator.class);

    @Configuration
    @EnableConfigurationProperties(AuthvaneProperties.class)
    static class TestConfig {}

    @Test
    void defaultsMatchSpecAndPassValidation() {
        contextRunner.run(
                context -> {
                    assertThat(context).hasNotFailed();
                    AuthvaneProperties props = context.getBean(AuthvaneProperties.class);

                    AuthvaneProperties.LoginLockout lockout = props.getSecurity().getLoginLockout();
                    assertThat(lockout.isEnabled()).isTrue();
                    assertThat(lockout.getMaxFailedAttempts()).isEqualTo(10);
                    assertThat(lockout.getFailureWindow()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(lockout.getBaseDuration()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(lockout.getMaxDuration()).isEqualTo(Duration.ofHours(24));

                    AuthvaneProperties.MailThrottle throttle =
                            props.getSecurity().getMailThrottle();
                    assertThat(throttle.isEnabled()).isTrue();
                    assertThat(throttle.getMaxPerRecipient()).isEqualTo(3);
                    assertThat(throttle.getWindow()).isEqualTo(Duration.ofHours(1));
                    assertThat(throttle.getRetention()).isEqualTo(Duration.ofHours(24));

                    AuthvaneProperties.Turnstile turnstile = props.getTurnstile();
                    assertThat(turnstile.getSecretKey()).isEmpty();
                    assertThat(turnstile.getSiteverifyUrl())
                            .isEqualTo("https://challenges.cloudflare.com/turnstile/v0/siteverify");
                    assertThat(turnstile.getConnectTimeout()).isEqualTo(Duration.ofSeconds(3));
                    assertThat(turnstile.getReadTimeout()).isEqualTo(Duration.ofSeconds(5));
                    assertThat(turnstile.isFailOpen()).isFalse();

                    AuthvaneProperties.Cleanup cleanup = props.getCleanup();
                    assertThat(cleanup.getExpiredTokenRetention()).isEqualTo(Duration.ofDays(7));
                    assertThat(cleanup.getFederatedAttemptRetention())
                            .isEqualTo(Duration.ofHours(24));
                    assertThat(cleanup.getFailedMailRetention()).isEqualTo(Duration.ofDays(30));
                    assertThat(cleanup.getMfaChallengeRetention()).isEqualTo(Duration.ofHours(24));
                    assertThat(cleanup.getBatchSize()).isEqualTo(1000);
                    assertThat(cleanup.getCron()).isEqualTo("0 0 3 * * *");

                    AuthvaneProperties.Mfa mfa = props.getMfa();
                    assertThat(mfa.getPlatformPolicy()).isEqualTo("OPTIONAL");
                    assertThat(mfa.getPlatformIssuer()).isEqualTo("Authvane");
                    assertThat(mfa.getTotp().getAlgorithm()).isEqualTo("SHA1");
                    assertThat(mfa.getTotp().getDigits()).isEqualTo(6);
                    assertThat(mfa.getTotp().getPeriod()).isEqualTo(Duration.ofSeconds(30));
                    assertThat(mfa.getTotp().getAllowedDriftSteps()).isEqualTo(1);
                    assertThat(mfa.getChallengeTtl()).isEqualTo(Duration.ofMinutes(5));
                    assertThat(mfa.getEnrollmentTtl()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(mfa.getChallengeMaxAttempts()).isEqualTo(5);
                    assertThat(mfa.getRecoveryCodeCount()).isEqualTo(10);
                    assertThat(mfa.getRecoveryCodeLength()).isEqualTo(10);

                    assertThat(props.getTokens().getIdTokenTtl()).isEqualTo(Duration.ofMinutes(10));
                    assertThat(props.getOidc().getDiscoveryCacheMaxAge())
                            .isEqualTo(Duration.ofHours(1));
                });
    }

    @Test
    void customValidValuesBindAndPassValidation() {
        contextRunner
                .withPropertyValues(
                        "authvane.security.login-lockout.enabled=false",
                        "authvane.security.login-lockout.max-failed-attempts=5",
                        "authvane.security.login-lockout.failure-window=10m",
                        "authvane.security.login-lockout.base-duration=5m",
                        "authvane.security.login-lockout.max-duration=1h",
                        "authvane.security.mail-throttle.enabled=false",
                        "authvane.security.mail-throttle.max-per-recipient=2",
                        "authvane.security.mail-throttle.window=30m",
                        "authvane.security.mail-throttle.retention=12h",
                        "authvane.turnstile.secret-key=secret",
                        "authvane.turnstile.siteverify-url=https://example.com/siteverify",
                        "authvane.turnstile.connect-timeout=2s",
                        "authvane.turnstile.read-timeout=4s",
                        "authvane.turnstile.fail-open=true",
                        "authvane.cleanup.expired-token-retention=14d",
                        "authvane.cleanup.federated-attempt-retention=12h",
                        "authvane.cleanup.failed-mail-retention=15d",
                        "authvane.cleanup.mfa-challenge-retention=48h",
                        "authvane.cleanup.batch-size=500",
                        "authvane.cleanup.cron=0 30 2 * * *",
                        "authvane.mfa.platform-policy=REQUIRED",
                        "authvane.mfa.platform-issuer=My Platform",
                        "authvane.mfa.totp.algorithm=SHA256",
                        "authvane.mfa.totp.digits=8",
                        "authvane.mfa.totp.period=60s",
                        "authvane.mfa.totp.allowed-drift-steps=2",
                        "authvane.mfa.challenge-ttl=10m",
                        "authvane.mfa.enrollment-ttl=20m",
                        "authvane.mfa.challenge-max-attempts=3",
                        "authvane.mfa.recovery-code-count=12",
                        "authvane.mfa.recovery-code-length=12",
                        "authvane.tokens.id-token-ttl=15m",
                        "authvane.oidc.discovery-cache-max-age=30m")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            AuthvaneProperties props = context.getBean(AuthvaneProperties.class);
                            assertThat(props.getSecurity().getLoginLockout().isEnabled()).isFalse();
                            assertThat(props.getSecurity().getLoginLockout().getMaxFailedAttempts())
                                    .isEqualTo(5);
                            assertThat(props.getSecurity().getMailThrottle().getMaxPerRecipient())
                                    .isEqualTo(2);
                            assertThat(props.getTurnstile().isFailOpen()).isTrue();
                            assertThat(props.getCleanup().getBatchSize()).isEqualTo(500);
                            assertThat(props.getCleanup().getMfaChallengeRetention())
                                    .isEqualTo(Duration.ofHours(48));
                            assertThat(props.getMfa().getPlatformPolicy()).isEqualTo("REQUIRED");
                            assertThat(props.getMfa().getPlatformIssuer()).isEqualTo("My Platform");
                            assertThat(props.getMfa().getTotp().getAlgorithm()).isEqualTo("SHA256");
                            assertThat(props.getMfa().getTotp().getDigits()).isEqualTo(8);
                            assertThat(props.getMfa().getTotp().getPeriod())
                                    .isEqualTo(Duration.ofSeconds(60));
                            assertThat(props.getMfa().getTotp().getAllowedDriftSteps())
                                    .isEqualTo(2);
                            assertThat(props.getMfa().getChallengeTtl())
                                    .isEqualTo(Duration.ofMinutes(10));
                            assertThat(props.getMfa().getEnrollmentTtl())
                                    .isEqualTo(Duration.ofMinutes(20));
                            assertThat(props.getMfa().getChallengeMaxAttempts()).isEqualTo(3);
                            assertThat(props.getMfa().getRecoveryCodeCount()).isEqualTo(12);
                            assertThat(props.getMfa().getRecoveryCodeLength()).isEqualTo(12);
                            assertThat(props.getTokens().getIdTokenTtl())
                                    .isEqualTo(Duration.ofMinutes(15));
                            assertThat(props.getOidc().getDiscoveryCacheMaxAge())
                                    .isEqualTo(Duration.ofMinutes(30));
                        });
    }

    @ParameterizedTest
    @CsvSource({
        "authvane.security.login-lockout.max-failed-attempts=2, AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_FAILED_ATTEMPTS",
        "authvane.security.login-lockout.failure-window=0s, AUTHVANE_SECURITY_LOGIN_LOCKOUT_FAILURE_WINDOW",
        "authvane.security.login-lockout.failure-window=-5m, AUTHVANE_SECURITY_LOGIN_LOCKOUT_FAILURE_WINDOW",
        "authvane.security.login-lockout.base-duration=0s, AUTHVANE_SECURITY_LOGIN_LOCKOUT_BASE_DURATION",
        "authvane.security.login-lockout.base-duration=-1m, AUTHVANE_SECURITY_LOGIN_LOCKOUT_BASE_DURATION",
        "authvane.security.login-lockout.max-duration=0s, AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_DURATION",
        "authvane.security.login-lockout.max-duration=5m, AUTHVANE_SECURITY_LOGIN_LOCKOUT_MAX_DURATION",
        "authvane.security.mail-throttle.max-per-recipient=0, AUTHVANE_SECURITY_MAIL_THROTTLE_MAX_PER_RECIPIENT",
        "authvane.security.mail-throttle.window=0s, AUTHVANE_SECURITY_MAIL_THROTTLE_WINDOW",
        "authvane.security.mail-throttle.window=-10m, AUTHVANE_SECURITY_MAIL_THROTTLE_WINDOW",
        "authvane.security.mail-throttle.retention=0s, AUTHVANE_SECURITY_MAIL_THROTTLE_RETENTION",
        "authvane.security.mail-throttle.retention=30m, AUTHVANE_SECURITY_MAIL_THROTTLE_RETENTION",
        "authvane.turnstile.siteverify-url=http://challenges.cloudflare.com/turnstile/v0/siteverify, AUTHVANE_TURNSTILE_SITEVERIFY_URL",
        "authvane.turnstile.siteverify-url=not a url, AUTHVANE_TURNSTILE_SITEVERIFY_URL",
        "authvane.turnstile.connect-timeout=0s, AUTHVANE_TURNSTILE_CONNECT_TIMEOUT",
        "authvane.turnstile.read-timeout=-1s, AUTHVANE_TURNSTILE_READ_TIMEOUT",
        "authvane.cleanup.expired-token-retention=0s, AUTHVANE_CLEANUP_EXPIRED_TOKEN_RETENTION",
        "authvane.cleanup.federated-attempt-retention=-1h, AUTHVANE_CLEANUP_FEDERATED_ATTEMPT_RETENTION",
        "authvane.cleanup.failed-mail-retention=0s, AUTHVANE_CLEANUP_FAILED_MAIL_RETENTION",
        "authvane.cleanup.mfa-challenge-retention=0s, AUTHVANE_CLEANUP_MFA_CHALLENGE_RETENTION",
        "authvane.cleanup.mfa-challenge-retention=-1h, AUTHVANE_CLEANUP_MFA_CHALLENGE_RETENTION",
        "authvane.cleanup.batch-size=99, AUTHVANE_CLEANUP_BATCH_SIZE",
        "authvane.cleanup.cron=invalid cron, AUTHVANE_CLEANUP_CRON",
        "authvane.mfa.platform-policy=MAYBE, AUTHVANE_MFA_PLATFORM_POLICY",
        "authvane.mfa.platform-issuer= , AUTHVANE_MFA_PLATFORM_ISSUER",
        "authvane.mfa.totp.algorithm=MD5, AUTHVANE_MFA_TOTP_ALGORITHM",
        "authvane.mfa.totp.digits=7, AUTHVANE_MFA_TOTP_DIGITS",
        "authvane.mfa.totp.period=45s, AUTHVANE_MFA_TOTP_PERIOD",
        "authvane.mfa.totp.allowed-drift-steps=-1, AUTHVANE_MFA_TOTP_ALLOWED_DRIFT_STEPS",
        "authvane.mfa.totp.allowed-drift-steps=3, AUTHVANE_MFA_TOTP_ALLOWED_DRIFT_STEPS",
        "authvane.mfa.challenge-ttl=0s, AUTHVANE_MFA_CHALLENGE_TTL",
        "authvane.mfa.enrollment-ttl=-5m, AUTHVANE_MFA_ENROLLMENT_TTL",
        "authvane.mfa.challenge-max-attempts=0, AUTHVANE_MFA_CHALLENGE_MAX_ATTEMPTS",
        "authvane.mfa.recovery-code-count=4, AUTHVANE_MFA_RECOVERY_CODE_COUNT",
        "authvane.mfa.recovery-code-count=21, AUTHVANE_MFA_RECOVERY_CODE_COUNT",
        "authvane.mfa.recovery-code-length=7, AUTHVANE_MFA_RECOVERY_CODE_LENGTH",
        "authvane.mfa.recovery-code-length=17, AUTHVANE_MFA_RECOVERY_CODE_LENGTH",
        "authvane.tokens.id-token-ttl=0s, AUTHVANE_TOKENS_ID_TOKEN_TTL",
        "authvane.tokens.id-token-ttl=-5m, AUTHVANE_TOKENS_ID_TOKEN_TTL",
        "authvane.oidc.discovery-cache-max-age=0s, AUTHVANE_OIDC_DISCOVERY_CACHE_MAX_AGE",
        "authvane.oidc.discovery-cache-max-age=-1h, AUTHVANE_OIDC_DISCOVERY_CACHE_MAX_AGE"
    })
    void invalidPropertyStopsStartupWithEnvVarName(String property, String expectedEnvVar) {
        contextRunner
                .withPropertyValues(property)
                .run(
                        context -> {
                            assertThat(context).hasFailed();
                            assertThat(context.getStartupFailure())
                                    .hasStackTraceContaining(expectedEnvVar);
                        });
    }

    @Test
    void smtpConfiguredWithoutMailFromFailsStartup() {
        contextRunner
                .withPropertyValues("spring.mail.host=localhost", "authvane.mail.from=")
                .run(
                        context -> {
                            assertThat(context).hasFailed();
                            assertThat(context.getStartupFailure())
                                    .hasStackTraceContaining("AUTHVANE_MAIL_FROM");
                        });
    }

    @Test
    void smtpNotConfiguredWithMailHealthEnabledFailsStartup() {
        contextRunner
                .withPropertyValues("spring.mail.host=", "management.health.mail.enabled=true")
                .run(
                        context -> {
                            assertThat(context).hasFailed();
                            assertThat(context.getStartupFailure())
                                    .hasStackTraceContaining("MANAGEMENT_HEALTH_MAIL_ENABLED");
                        });
    }

    @Test
    void smtpNotConfiguredWithMailHealthDisabledPassesValidation() {
        contextRunner
                .withPropertyValues("spring.mail.host=", "management.health.mail.enabled=false")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void smtpConfiguredWithMailFromPassesValidation() {
        contextRunner
                .withPropertyValues(
                        "spring.mail.host=localhost", "authvane.mail.from=no-reply@example.com")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
