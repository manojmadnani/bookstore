package com.bookworm.bookstore;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** A clock for tests. It follows the real time until a test sets a fixed time with {@link #set}. */
class MutableClock extends Clock {

    private volatile Instant fixed;

    void set(Instant instant) {
        this.fixed = instant;
    }

    void reset() {
        this.fixed = null;
    }

    @Override
    public ZoneId getZone() {
        return ZoneId.systemDefault();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        Instant value = fixed;
        return value != null ? value : Instant.now();
    }
}
