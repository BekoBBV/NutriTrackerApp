package com.bekob.nutriscan.nutrition;

/**
 * Nutrition for one food, already scaled to the grams eaten.
 *
 * @param found           false = USDA had no usable match; all values are null then
 * @param usdaFdcId       which USDA food was used (null if not found)
 * @param usdaDescription USDA's name for it, shown in the app so the user can spot a bad match
 * @param per100          USDA's values per 100 g (null if not found). The app sends these to
 *                        {@code POST /api/log}, which scales them itself.
 */
public record NutritionItemDto(
        String name,
        double grams,
        boolean found,
        Long usdaFdcId,
        String usdaDescription,
        String usdaDataType,
        Double kcal,
        Double proteinG,
        Double carbsG,
        Double fatG,
        Double sugarG,
        Per100 per100) {
}
