package com.bekob.nutriscan.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Day boundaries in the user's time zone (Europe/Sofia), shared by the food log and water. */
public final class Days {

    private Days() {
    }

    /**
     * Midnight of that date in the given zone, as an exact moment. Uses ZonedDateTime, so a day
     * with a daylight-saving switch is 23 or 25 hours long, as it really is.
     */
    public static Instant startOf(LocalDate date, ZoneId zone) {
        return ZonedDateTime.of(date.atStartOfDay(), zone).toInstant();
    }
}
