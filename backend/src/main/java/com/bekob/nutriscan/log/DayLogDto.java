package com.bekob.nutriscan.log;

import java.time.LocalDate;
import java.util.List;

/**
 * Response of {@code GET /api/log?date=...}: one day, grouped by meal.
 *
 * @param remainingKcal        goal minus eaten (negative = over the goal)
 * @param verifiedKcalPercent  share of today's kcal whose amount is real, not AI-estimated
 *                             (0-100); null when nothing is logged
 * @param meals                always all four meals in order, empty ones included
 */
public record DayLogDto(
        LocalDate date,
        int goalKcal,
        MacroTotals totals,
        double remainingKcal,
        Integer verifiedKcalPercent,
        List<Meal> meals) {

    public record Meal(MealType mealType, MacroTotals totals, List<FoodEntryDto> entries) {
    }
}
