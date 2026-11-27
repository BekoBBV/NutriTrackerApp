package com.bekob.nutriscan.log;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data generates the SQL from the method name:
 * {@code ... WHERE logged_at >= ?1 AND logged_at < ?2 ORDER BY logged_at} (uses the index from V1).
 */
public interface FoodEntryRepository extends JpaRepository<FoodEntry, Long> {

    /** Entries in [from, to): "from" included, "to" excluded, so days never overlap. */
    List<FoodEntry> findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(Instant from, Instant to);
}
