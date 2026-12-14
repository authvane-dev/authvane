package dev.authvane.core.service;

import java.time.Duration;

/** Immutable TOTP configuration parameters stored per enrolled factor. */
public record TotpParameters(String algorithm, int digits, Duration period) {

    public String jcaMacAlgorithm() {
        return switch (algorithm) {
            case "SHA1" -> "HmacSHA1";
            case "SHA256" -> "HmacSHA256";
            case "SHA512" -> "HmacSHA512";
            default ->
                    throw new IllegalArgumentException("Unsupported TOTP algorithm: " + algorithm);
        };
    }

    public int secretByteLength() {
        return switch (algorithm) {
            case "SHA1" -> 20;
            case "SHA256" -> 32;
            case "SHA512" -> 64;
            default ->
                    throw new IllegalArgumentException("Unsupported TOTP algorithm: " + algorithm);
        };
    }
}
