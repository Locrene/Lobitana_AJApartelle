package edu.cit.lobitana.ajapartelle.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A fixed clock that a test can move forward, e.g. past a request's expiry time (FR-010). */
public class MutableClock extends Clock {
    private volatile Instant instant;
    private final ZoneId zone;

    public MutableClock(Instant instant, ZoneId zone) {
        this.instant = instant;
        this.zone = zone;
    }

    public void set(Instant instant) { this.instant = instant; }

    public void advance(Duration duration) { this.instant = instant.plus(duration); }

    @Override public ZoneId getZone() { return zone; }

    @Override public Clock withZone(ZoneId zone) { return new MutableClock(instant, zone); }

    @Override public Instant instant() { return instant; }
}
