package com.bekob.nutriscan.product;

import java.time.Clock;

/**
 * How many Open Food Facts lookups the WHOLE server may make per minute (code review, Phase 8).
 *
 * <p>Why on top of the per-IP rate limit: Open Food Facts counts 15 product reads per minute per
 * IP address, and all our lookups come from the one Render server. A per-client limit alone would
 * let two phones (or several IPs using an extracted app key) together exceed it, and then every
 * barcode scan would fail. A fixed window per minute, like {@code RateLimitFilter}; synchronized
 * because one instance is shared by all request threads (at most 20).
 */
final class LookupBudget {

    private final int perMinute;
    private final Clock clock;
    private long minute = -1;
    private int used;

    LookupBudget(int perMinute, Clock clock) {
        this.perMinute = perMinute;
        this.clock = clock;
    }

    /** Seconds until the next minute starts, when the budget is fresh again (1-60). */
    long secondsUntilNextMinute() {
        return 60 - (clock.millis() / 1000) % 60;
    }

    /** True if one more lookup fits into this minute (and counts it). */
    synchronized boolean tryUse() {
        long now = clock.millis() / 60_000;
        if (now != minute) {
            minute = now;
            used = 0;
        }
        if (used >= perMinute) {
            return false;
        }
        used++;
        return true;
    }
}
