package com.skillbuilder.account;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** A clock that stands still until a test moves it, so expiry can be tested without waiting. */
class MutableClock extends Clock {

    private volatile Instant now;

    MutableClock() {
        reset();
    }

    void reset() {
        now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    void advance(Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
