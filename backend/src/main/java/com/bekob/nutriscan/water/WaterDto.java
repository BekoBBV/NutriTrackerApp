package com.bekob.nutriscan.water;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Request and response shapes of {@code /api/water}. */
public final class WaterDto {

    private WaterDto() {
    }

    /** Body of POST /api/water: one drink, 1-2000 ml (same limits as the database CHECK). */
    public record AddRequest(@NotNull @Min(1) @Max(2000) Integer amountMl) {
    }

    public record Entry(long id, int amountMl, Instant loggedAt) {
        static Entry from(WaterEntry e) {
            return new Entry(e.getId(), e.getAmountMl(), e.getLoggedAt());
        }
    }

    /** One day's water: total vs. goal, and the entries (the app's "Undo" deletes the last one). */
    public record Day(LocalDate date, int totalMl, int goalMl, List<Entry> entries) {
    }
}
