package com.company.uaa.service.support;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/** Generates RFC 9562 version 7 UUIDs for values that are not entity identifiers. */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private UuidV7() {}

    public static UUID next(Clock clock) {
        long millis = clock.millis();
        long randA = RANDOM.nextInt(1 << 12);
        long randB = RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL;

        long mostSigBits = (millis << 16) | 0x7000L | randA;
        long leastSigBits = 0x8000_0000_0000_0000L | randB;
        return new UUID(mostSigBits, leastSigBits);
    }
}
