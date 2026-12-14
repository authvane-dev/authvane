package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.authvane.core.service.support.Base32;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Base32Test {

    @ParameterizedTest
    @CsvSource({
        "'', ''",
        "f, MY",
        "fo, MZXQ",
        "foo, MZXW6",
        "foob, MZXW6YQ",
        "fooba, MZXW6YTB",
        "foobar, MZXW6YTBOI"
    })
    void rfc4648EncodeAndDecodeRoundTrip(String plain, String expectedBase32) {
        byte[] bytes = plain.getBytes(StandardCharsets.UTF_8);
        assertThat(Base32.encode(bytes)).isEqualTo(expectedBase32);
        assertThat(Base32.decode(expectedBase32)).isEqualTo(bytes);
    }

    @Test
    void decodeIgnoresCasePaddingWhitespaceAndHyphens() {
        byte[] decoded = Base32.decode("  mzxw-6ytb oi== ");
        assertThat(new String(decoded, StandardCharsets.UTF_8)).isEqualTo("foobar");
    }

    @Test
    void decodeRejectsInvalidCharacter() {
        assertThatThrownBy(() -> Base32.decode("MZXW6018"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
