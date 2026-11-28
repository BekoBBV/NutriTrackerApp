package com.bekob.nutriscan.water;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WaterEntryRepository extends JpaRepository<WaterEntry, Long> {

    /** Entries of one day: [start of day, start of next day) in the user's time zone. Uses the logged_at index. */
    List<WaterEntry> findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(Instant from, Instant to);
}
