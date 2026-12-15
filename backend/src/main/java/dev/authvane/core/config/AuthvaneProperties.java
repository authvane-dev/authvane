package dev.authvane.core.config;

import java.time.Duration;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "authvane")
public class AuthvaneProperties {

    /** Base64-encoded 32-byte AES key used for encrypting private keys and sensitive data. */
    private String keyEncryptionKey;

    private String publicBaseUrl = "http://localhost:8080";

    private String consoleOrigin = "http://localhost:4200";

    private List<String> trustedProxies = List.of("127.0.0.1", "::1");

    private Tokens tokens = new Tokens();

    private Mail mail = new Mail();

    private Audit audit = new Audit();

    private Security security = new Security();

    private Turnstile turnstile = new Turnstile();

    private Cleanup cleanup = new Cleanup();

    private Mfa mfa = new Mfa();

    private Oidc oidc = new Oidc();

    private Platform platform = new Platform();

    @Getter
    @Setter
    public static class Audit {
        private Duration retention = Duration.ofDays(365);
    }

    @Getter
    @Setter
    public static class Security {
        private LoginLockout loginLockout = new LoginLockout();
        private MailThrottle mailThrottle = new MailThrottle();
    }

    @Getter
    @Setter
    public static class LoginLockout {
        private boolean enabled = true;
        private int maxFailedAttempts = 10;
        private Duration failureWindow = Duration.ofMinutes(15);
        private Duration baseDuration = Duration.ofMinutes(15);
        private Duration maxDuration = Duration.ofHours(24);
    }

    @Getter
    @Setter
    public static class MailThrottle {
        private boolean enabled = true;
        private int maxPerRecipient = 3;
        private Duration window = Duration.ofHours(1);
        private Duration retention = Duration.ofHours(24);
    }

    @Getter
    @Setter
    public static class Turnstile {
        private String secretKey = "";
        private String siteverifyUrl = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
        private Duration connectTimeout = Duration.ofSeconds(3);
        private Duration readTimeout = Duration.ofSeconds(5);
        private boolean failOpen = false;
    }

    @Getter
    @Setter
    public static class Cleanup {
        private Duration expiredTokenRetention = Duration.ofDays(7);
        private Duration federatedAttemptRetention = Duration.ofHours(24);
        private Duration failedMailRetention = Duration.ofDays(30);
        private Duration mfaChallengeRetention = Duration.ofHours(24);
        private int batchSize = 1000;
        private String cron = "0 0 3 * * *";
    }

    @Getter
    @Setter
    public static class Tokens {
        private Duration accessTokenTtl = Duration.ofMinutes(10);
        private Duration idTokenTtl = Duration.ofMinutes(10);
        private Duration refreshTokenTtl = Duration.ofDays(14);
        private Duration sessionMaxLifetime = Duration.ofDays(90);
        private Duration emailVerificationTtl = Duration.ofHours(24);
        private Duration passwordResetTtl = Duration.ofMinutes(15);
        private Duration invitationTtl = Duration.ofHours(72);
    }

    @Getter
    @Setter
    public static class Mfa {
        private String platformPolicy = "OPTIONAL";
        private String platformIssuer = "Authvane";
        private Totp totp = new Totp();
        private Duration challengeTtl = Duration.ofMinutes(5);
        private Duration enrollmentTtl = Duration.ofMinutes(15);
        private int challengeMaxAttempts = 5;
        private int recoveryCodeCount = 10;
        private int recoveryCodeLength = 10;
    }

    @Getter
    @Setter
    public static class Totp {
        private String algorithm = "SHA1";
        private int digits = 6;
        private Duration period = Duration.ofSeconds(30);
        private int allowedDriftSteps = 1;
    }

    @Getter
    @Setter
    public static class Oidc {
        private Duration discoveryCacheMaxAge = Duration.ofHours(1);
    }

    @Getter
    @Setter
    public static class Mail {
        private String from = "no-reply@authvane.company.com";
        private String platformName = "Authvane Platform";
    }

    @Getter
    @Setter
    public static class Platform {
        private PlatformSignupMode signup = PlatformSignupMode.OPEN;
    }
}
