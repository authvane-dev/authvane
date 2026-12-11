package com.authvane.core.service.impl;

import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TotpServiceImpl implements TotpService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int[] DIGITS_POWER = {
        1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000
    };

    private final Clock clock;

    @Override
    public byte[] generateSecret(TotpParameters params) {
        byte[] secret = new byte[params.secretByteLength()];
        SECURE_RANDOM.nextBytes(secret);
        return secret;
    }

    @Override
    public String generate(TotpParameters params, byte[] secret, long step) {
        if (params.digits() != 6 && params.digits() != 8) {
            throw new IllegalArgumentException("Unsupported TOTP digits: " + params.digits());
        }
        byte[] counter = ByteBuffer.allocate(8).putLong(step).array();
        byte[] hash = hmac(params.jcaMacAlgorithm(), secret, counter);
        int offset = hash[hash.length - 1] & 0x0F;
        int binary =
                ((hash[offset] & 0x7F) << 24)
                        | ((hash[offset + 1] & 0xFF) << 16)
                        | ((hash[offset + 2] & 0xFF) << 8)
                        | (hash[offset + 3] & 0xFF);
        int otp = binary % DIGITS_POWER[params.digits()];
        return String.format("%0" + params.digits() + "d", otp);
    }

    @Override
    public OptionalLong verify(
            TotpParameters params, byte[] secret, String code, Long lastUsedStep, int driftSteps) {
        if (code == null
                || code.length() != params.digits()
                || !code.chars().allMatch(Character::isDigit)) {
            return OptionalLong.empty();
        }
        long currentStep = clock.instant().getEpochSecond() / params.period().toSeconds();
        byte[] suppliedBytes = code.getBytes(StandardCharsets.US_ASCII);
        for (long step = currentStep - driftSteps; step <= currentStep + driftSteps; step++) {
            // Refuses a code that was already accepted, even inside the drift window
            if ((lastUsedStep == null || step > lastUsedStep)
                    && MessageDigest.isEqual(
                            generate(params, secret, step).getBytes(StandardCharsets.US_ASCII),
                            suppliedBytes)) {
                return OptionalLong.of(step);
            }
        }
        return OptionalLong.empty();
    }

    @Override
    public String otpauthUri(
            String issuer, String accountName, String base32Secret, TotpParameters params) {
        String encodedIssuer = encodeUriComponent(issuer);
        String encodedAccount = encodeUriComponent(accountName);
        return "otpauth://totp/"
                + encodedIssuer
                + ":"
                + encodedAccount
                + "?secret="
                + base32Secret
                + "&issuer="
                + encodedIssuer
                + "&algorithm="
                + params.algorithm()
                + "&digits="
                + params.digits()
                + "&period="
                + params.period().toSeconds();
    }

    private byte[] hmac(String jcaAlgorithm, byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(jcaAlgorithm);
            mac.init(new SecretKeySpec(key, jcaAlgorithm));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute TOTP HMAC", e);
        }
    }

    private String encodeUriComponent(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
