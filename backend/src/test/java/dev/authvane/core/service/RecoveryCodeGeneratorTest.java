package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.service.impl.RecoveryCodeGeneratorImpl;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecoveryCodeGeneratorTest {

    private final RecoveryCodeGeneratorImpl generator = new RecoveryCodeGeneratorImpl();

    @Test
    void generatesConfiguredCountLengthAlphabetAndTwoGroups() {
        List<String> codes = generator.generate(10, 10);

        assertThat(codes).hasSize(10);
        assertThat(new HashSet<>(codes)).hasSize(10);
        for (String code : codes) {
            assertThat(code).matches("^[A-Z2-7]{5}-[A-Z2-7]{5}$");
        }
    }

    @Test
    void handlesOddLengthGrouping() {
        List<String> codes = generator.generate(5, 9);
        assertThat(codes).hasSize(5);
        for (String code : codes) {
            assertThat(code).matches("^[A-Z2-7]{4}-[A-Z2-7]{5}$");
        }
    }

    @Test
    void normalizeStripsSeparatorsAndUppercasesAndHashesDeterministically() {
        String normalized = generator.normalize("  k7qm2 - xp4ra ");
        assertThat(normalized).isEqualTo("K7QM2XP4RA");

        String hash1 = generator.hash(normalized);
        String hash2 = generator.hash(generator.normalize("K7QM2-XP4RA"));
        assertThat(hash1).hasSize(64).matches("^[0-9a-f]{64}$").isEqualTo(hash2);
    }
}
