package com.bekob.nutriscan.profile;

import com.bekob.nutriscan.profile.GoalCalculator.ActivityLevel;
import com.bekob.nutriscan.profile.GoalCalculator.GoalType;
import com.bekob.nutriscan.profile.GoalCalculator.Sex;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Response of {@code /api/profile}: the goals, the onboarding state, the body data and, if body data
 * exists, the calculated suggestion with its explanation.
 *
 * @param goalOverridden true = the kcal goal was typed by the user, not taken from the calculation
 * @param body           null until onboarding was completed
 * @param calculation    null without body data
 */
public record ProfileDto(
        int dailyKcalGoal,
        int dailyWaterGoalMl,
        boolean onboardingDone,
        boolean goalOverridden,
        Body body,
        GoalCalculator.Result calculation) {

    /**
     * Body data, as request ({@code PUT /api/profile/body}) and inside the response. Same limits as
     * the database CHECKs in V4: adults, realistic heights and weights (the formula's range).
     */
    public record Body(
            @NotNull Sex sex,
            @NotNull @Min(18) @Max(100) Integer age,
            @NotNull @Min(120) @Max(230) Integer heightCm,
            @NotNull @DecimalMin("35") @DecimalMax("300") Double weightKg,
            @NotNull ActivityLevel activityLevel,
            @NotNull GoalType goalType) {
    }

    /**
     * Request of {@code PUT /api/profile}: the goals as typed in Settings (800-6000 kcal,
     * 500-6000 ml; the water goal may be left out to keep it).
     */
    public record Goals(
            @NotNull @Min(800) @Max(6000) Integer dailyKcalGoal,
            @Min(500) @Max(6000) Integer dailyWaterGoalMl) {
    }
}
