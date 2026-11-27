package com.bekob.nutriscan.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * "What time is it for the user?"
 *
 * <p>The server runs in UTC (Phase 4), but "today" must start at midnight in Bulgaria,
 * or a snack at 01:00 Sofia time would land on yesterday. Services ask this {@link Clock}
 * instead of calling {@code LocalDate.now()}, so tests can pass a fixed clock and check
 * the midnight edge cases exactly.
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(@Value("${nutriscan.time-zone}") ZoneId userZone) {
        return Clock.system(userZone);
    }
}
