package com.bekob.nutriscan.nutrition;

/** One result of the manual USDA search: what the user picks from, values per 100 g. */
public record FoodSearchItem(long fdcId, String description, String dataType, Per100 per100) {
}
