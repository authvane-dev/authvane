package com.authvane.core.config;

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
                    assertThat(cleanup.getBatchSize()).isEqualTo(1000);
                    assertThat(cleanup.getCron()).isEqualTo("0 0 3 * * *");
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
                        "authvane.cleanup.batch-size=500",
                        "authvane.cleanup.cron=0 30 2 * * *")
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
        "authvane.cleanup.batch-size=99, AUTHVANE_CLEANUP_BATCH_SIZE",
        "authvane.cleanup.cron=invalid cron, AUTHVANE_CLEANUP_CRON"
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
}
