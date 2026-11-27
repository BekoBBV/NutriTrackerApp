package com.bekob.nutriscan.nutrition;

/**
 * One USDA food with the nutrients we use, all per 100 g. A value USDA doesn't list is null.
 *
 * @param fdcId       USDA's ID, e.g. 2709628 (links to fdc.nal.usda.gov)
 * @param description USDA's name, e.g. "Spinach, creamed"
 * @param dataType    "Survey (FNDDS)", "Foundation" or "SR Legacy"
 */
public record UsdaFood(
        long fdcId,
        String description,
        String dataType,
        Double kcal,
        Double proteinG,
        Double carbsG,
        Double fatG,
        Double sugarG) {
}
