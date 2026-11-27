package com.bekob.nutriscan.nutrition;

import java.util.List;

/**
 * Response of {@code POST /api/nutrition/calculate}.
 *
 * @param source   where the numbers come from (never from the AI)
 * @param totals   sum over the items that were found
 * @param warnings e.g. foods USDA didn't know
 */
public record CalculationDto(
        String source,
        List<NutritionItemDto> items,
        Totals totals,
        List<String> warnings) {

    /** Sugar is left out of the totals: many USDA foods don't list it, so a sum would mislead. */
    public record Totals(double kcal, double proteinG, double carbsG, double fatG) {
    }
}
