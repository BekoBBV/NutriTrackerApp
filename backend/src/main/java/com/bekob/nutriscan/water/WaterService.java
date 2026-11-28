package com.bekob.nutriscan.water;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.profile.ProfileService;

/** Water tracking (Phase 7b): taps of +250 / +500 ml, summed per day in the user's time zone. */
@Service
public class WaterService {

    private final WaterEntryRepository repository;
    private final ProfileService profileService;
    private final Clock clock;

    public WaterService(WaterEntryRepository repository, ProfileService profileService, Clock clock) {
        this.repository = repository;
        this.profileService = profileService;
        this.clock = clock;
    }

    @Transactional
    public WaterDto.Entry add(int amountMl) {
        return WaterDto.Entry.from(repository.save(new WaterEntry(amountMl, clock.instant())));
    }

    /** Today's water in the user's time zone (Europe/Sofia), not the server's. */
    @Transactional(readOnly = true)
    public WaterDto.Day today() {
        ZoneId zone = clock.getZone();
        LocalDate date = LocalDate.now(clock);
        List<WaterDto.Entry> entries = repository
                .findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(startOf(date, zone), startOf(date.plusDays(1), zone))
                .stream().map(WaterDto.Entry::from).toList();
        int total = entries.stream().mapToInt(WaterDto.Entry::amountMl).sum();
        return new WaterDto.Day(date, total, profileService.dailyWaterGoalMl(), entries);
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("Water entry " + id + " not found.");
        }
        repository.deleteById(id);
    }

    /** Midnight of that date in the user's zone, as an exact moment (handles DST days). Same as the food log. */
    private static Instant startOf(LocalDate date, ZoneId zone) {
        return ZonedDateTime.of(date.atStartOfDay(), zone).toInstant();
    }
}
