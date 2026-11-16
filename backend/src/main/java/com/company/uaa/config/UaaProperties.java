package com.company.uaa.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "uaa")
public class UaaProperties {

    /**
     * Base64-encoded 32-byte AES key used for encrypting private keys and sensitive data.
     */
    private String keyEncryptionKey;

    private String publicBaseUrl = "http://localhost:8080";

    private String consoleOrigin = "http://localhost:4200";

    private List<String> trustedProxies = List.of("127.0.0.1", "::1");

    private Tokens tokens = new Tokens();

    private Mail mail = new Mail();

    @Getter
    @Setter
    public static class Tokens {
        private Duration accessTokenTtl = Duration.ofMinutes(10);
        private Duration refreshTokenTtl = Duration.ofDays(14);
        private Duration sessionMaxLifetime = Duration.ofDays(90);
        private Duration emailVerificationTtl = Duration.ofHours(24);
        private Duration passwordResetTtl = Duration.ofMinutes(15);
        private Duration invitationTtl = Duration.ofHours(72);
    }

    @Getter
    @Setter
    public static class Mail {
        private String from = "no-reply@uaa.company.com";
        private String platformName = "UAA Platform";
    }
}
