package com.bekob.nutriscan.profile;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request and response of {@code /api/profile}. Same limits as the database CHECK
 * (800-6000), so a bad value gets a readable 400 instead of a database error.
 */
public record ProfileDto(@NotNull @Min(800) @Max(6000) Integer dailyKcalGoal) {
}
