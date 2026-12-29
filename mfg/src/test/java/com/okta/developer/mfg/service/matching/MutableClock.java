package com.okta.developer.mfg.service.matching;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/** Test {@link Clock} whose instant can be moved forward deterministically. */
final class MutableClock extends Clock {

    private final AtomicReference<Instant> current;
    private final ZoneId zone;

    MutableClock(Instant start) {
        this(start, ZoneOffset.UTC);
    }

    private MutableClock(Instant start, ZoneId zone) {
        this.current = new AtomicReference<>(start);
        this.zone = zone;
    }

    void advance(Duration duration) {
        current.updateAndGet(instant -> instant.plus(duration));
    }

    void set(Instant instant) {
        current.set(instant);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new MutableClock(current.get(), zone);
    }

    @Override
    public Instant instant() {
        return current.get();
    }
}
