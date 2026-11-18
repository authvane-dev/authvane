package com.company.uaa.service.support;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.support.MutableClock;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    @DisplayName("generatesVersionSevenWithRfcVariant: version is 7 and variant is 2")
    void generatesVersionSevenWithRfcVariant() {
        MutableClock clock = new MutableClock(Instant.now());
        UUID uuid = UuidV7.next(clock);

        assertEquals(7, uuid.version());
        assertEquals(2, uuid.variant());
    }

    @Test
    @DisplayName("embedsClockMillisecondsInFirst48Bits: first 48 bits match clock.millis()")
    void embedsClockMillisecondsInFirst48Bits() {
        Instant fixed = Instant.ofEpochMilli(1715000000123L);
        MutableClock clock = new MutableClock(fixed);

        UUID uuid = UuidV7.next(clock);
        long epochMillis = uuid.getMostSignificantBits() >>> 16;

        assertEquals(1715000000123L, epochMillis);
        assertEquals(clock.millis(), epochMillis);
    }

    @Test
    @DisplayName(
            "laterClockProducesGreaterValue: increasing clock produces greater value in unsigned order")
    void laterClockProducesGreaterValue() {
        Instant t1 = Instant.ofEpochMilli(1715000000000L);
        MutableClock clock = new MutableClock(t1);

        UUID uuid1 = UuidV7.next(clock);

        clock.advance(java.time.Duration.ofMillis(1));
        UUID uuid2 = UuidV7.next(clock);

        int cmp =
                Long.compareUnsigned(
                        uuid1.getMostSignificantBits(), uuid2.getMostSignificantBits());
        assertTrue(cmp < 0, "uuid2 most significant bits should be greater than uuid1");
    }

    @Test
    @DisplayName(
            "valuesAreUnique: 10,000 values generated within same millisecond are all distinct")
    void valuesAreUnique() {
        MutableClock clock = new MutableClock(Instant.ofEpochMilli(1715000000000L));
        Set<UUID> set = new HashSet<>(10_000);

        for (int i = 0; i < 10_000; i++) {
            UUID id = UuidV7.next(clock);
            set.add(id);
        }

        assertEquals(
                10_000,
                set.size(),
                "All 10,000 UUIDs generated in the same millisecond must be unique");
    }
}
