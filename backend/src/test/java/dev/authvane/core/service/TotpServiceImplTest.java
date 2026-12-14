package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.service.impl.TotpServiceImpl;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TotpServiceImplTest {

    // RFC 6238 Appendix B test secrets
    private static final byte[] SEED_SHA1 =
            "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEED_SHA256 =
            "12345678901234567890123456789012".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEED_SHA512 =
            "1234567890123456789012345678901234567890123456789012345678901234"
                    .getBytes(StandardCharsets.US_ASCII);

    @ParameterizedTest
    @CsvSource({
        "59, SHA1, 94287082",
        "59, SHA256, 46119246",
        "59, SHA512, 90693936",
        "1111111109, SHA1, 07081804",
        "1111111109, SHA256, 68084774",
        "1111111109, SHA512, 25091201",
        "1111111111, SHA1, 14050471",
        "1111111111, SHA256, 67062674",
        "1111111111, SHA512, 99943326",
        "1234567890, SHA1, 89005924",
        "1234567890, SHA256, 91819424",
        "1234567890, SHA512, 93441116",
        "2000000000, SHA1, 69279037",
        "2000000000, SHA256, 90698825",
        "2000000000, SHA512, 38618901",
        "20000000000, SHA1, 65353130",
        "20000000000, SHA256, 77737706",
        "20000000000, SHA512, 47863826"
    })
    void rfc6238TestVectorsMatchForEightAndSixDigits(
            long epochSeconds, String algorithm, String expectedEightDigits) {
        TotpServiceImpl service =
                new TotpServiceImpl(
                        Clock.fixed(Instant.ofEpochSecond(epochSeconds), ZoneOffset.UTC));
        byte[] secret =
                switch (algorithm) {
                    case "SHA1" -> SEED_SHA1;
                    case "SHA256" -> SEED_SHA256;
                    case "SHA512" -> SEED_SHA512;
                    default -> throw new IllegalArgumentException(algorithm);
                };
        long step = epochSeconds / 30L;

        TotpParameters params8 = new TotpParameters(algorithm, 8, Duration.ofSeconds(30));
        assertThat(service.generate(params8, secret, step)).isEqualTo(expectedEightDigits);

        TotpParameters params6 = new TotpParameters(algorithm, 6, Duration.ofSeconds(30));
        assertThat(service.generate(params6, secret, step))
                .isEqualTo(expectedEightDigits.substring(2));
    }

    @Test
    void verifyRespectsDriftWindowAndRefusesReusedSteps() {
        long baseEpoch = 1_700_000_010L;
        long currentStep = baseEpoch / 30L;
        TotpServiceImpl service =
                new TotpServiceImpl(Clock.fixed(Instant.ofEpochSecond(baseEpoch), ZoneOffset.UTC));
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));

        String prevCode = service.generate(params, SEED_SHA1, currentStep - 1);
        String currentCode = service.generate(params, SEED_SHA1, currentStep);
        String nextCode = service.generate(params, SEED_SHA1, currentStep + 1);
        String tooOldCode = service.generate(params, SEED_SHA1, currentStep - 2);
        String tooNewCode = service.generate(params, SEED_SHA1, currentStep + 2);

        // Inside drift=1
        assertThat(service.verify(params, SEED_SHA1, prevCode, null, 1))
                .isEqualTo(OptionalLong.of(currentStep - 1));
        assertThat(service.verify(params, SEED_SHA1, currentCode, null, 1))
                .isEqualTo(OptionalLong.of(currentStep));
        assertThat(service.verify(params, SEED_SHA1, nextCode, null, 1))
                .isEqualTo(OptionalLong.of(currentStep + 1));

        // Outside drift=1
        assertThat(service.verify(params, SEED_SHA1, tooOldCode, null, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, tooNewCode, null, 1)).isEmpty();

        // Drift=0 accepts only currentStep
        assertThat(service.verify(params, SEED_SHA1, prevCode, null, 0)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, currentCode, null, 0))
                .isEqualTo(OptionalLong.of(currentStep));

        // Refuses reused step and older steps
        assertThat(service.verify(params, SEED_SHA1, currentCode, currentStep, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, prevCode, currentStep, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, nextCode, currentStep, 1))
                .isEqualTo(OptionalLong.of(currentStep + 1));
    }

    @Test
    void verifyRejectsMalformedCodes() {
        TotpServiceImpl service =
                new TotpServiceImpl(
                        Clock.fixed(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC));
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));

        assertThat(service.verify(params, SEED_SHA1, null, null, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, "", null, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, "12345", null, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, "1234567", null, 1)).isEmpty();
        assertThat(service.verify(params, SEED_SHA1, "12345a", null, 1)).isEmpty();
    }

    @Test
    void otpauthUriPercentEncodesIssuerAndAccountName() {
        TotpServiceImpl service = new TotpServiceImpl(Clock.systemUTC());
        TotpParameters params = new TotpParameters("SHA256", 8, Duration.ofSeconds(60));

        String uri =
                service.otpauthUri("Acme Corp", "ada+ü@example.com", "JBSWY3DPEHPK3PXP", params);

        assertThat(uri)
                .isEqualTo(
                        "otpauth://totp/Acme%20Corp:ada%2B%C3%BC%40example.com"
                                + "?secret=JBSWY3DPEHPK3PXP"
                                + "&issuer=Acme%20Corp"
                                + "&algorithm=SHA256"
                                + "&digits=8"
                                + "&period=60");
    }

    @Test
    void generateSecretMatchesAlgorithmKeyLength() {
        TotpServiceImpl service = new TotpServiceImpl(Clock.systemUTC());
        assertThat(service.generateSecret(new TotpParameters("SHA1", 6, Duration.ofSeconds(30))))
                .hasSize(20);
        assertThat(service.generateSecret(new TotpParameters("SHA256", 6, Duration.ofSeconds(30))))
                .hasSize(32);
        assertThat(service.generateSecret(new TotpParameters("SHA512", 6, Duration.ofSeconds(30))))
                .hasSize(64);
    }
}
