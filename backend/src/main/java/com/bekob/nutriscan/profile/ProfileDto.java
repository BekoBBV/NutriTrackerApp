package com.bekob.nutriscan.profile;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request and response of {@code /api/profile}. Same limits as the database CHECKs, so a bad value
 * gets a readable 400 instead of a database error.
 *
 * @param dailyWaterGoalMl Phase 7b (V3); may be left out in a request to keep the current value
 */
public record ProfileDto(
        @NotNull @Min(800) @Max(6000) Integer dailyKcalGoal,
        @Min(500) @Max(6000) Integer dailyWaterGoalMl) {
}
