package dev.authvane.core.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public class MutableClock extends Clock {

    private Instant instant;
    private final ZoneId zone;

    public MutableClock(Instant initialInstant) {
        this(initialInstant, ZoneOffset.UTC);
    }

    public MutableClock(Instant initialInstant, ZoneId zone) {
        this.instant = initialInstant;
        this.zone = zone;
    }

    public static MutableClock epoch() {
        return new MutableClock(Instant.EPOCH);
    }

    public static MutableClock now() {
        return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    public synchronized void advance(Duration duration) {
        this.instant = this.instant.plus(duration);
    }

    public synchronized void setInstant(Instant newInstant) {
        this.instant = newInstant;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new MutableClock(this.instant, zone);
    }

    @Override
    public synchronized Instant instant() {
        return instant;
    }
}
