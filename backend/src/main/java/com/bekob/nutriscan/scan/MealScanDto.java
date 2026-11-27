package com.bekob.nutriscan.scan;

import java.util.List;

/**
 * Response of {@code POST /api/scan/meal}: what's on the plate, NOT the calories.
 * The app shows this list for editing, then sends it to {@code /api/nutrition/calculate}.
 *
 * @param models   both Cloudflare models that worked on this answer
 * @param warnings things to double-check (grams are always AI estimates)
 */
public record MealScanDto(
        Models models,
        List<Item> items,
        List<String> warnings) {

    /**
     * @param vision model that recognized the foods and estimated grams
     * @param text   model that turned the names into USDA search terms (null if it was unavailable)
     */
    public record Models(String vision, String text) {
    }

    /**
     * @param detectedName    what the vision model called it, e.g. "roasted zucchini"
     * @param searchTerm      USDA-friendly term from the text model, e.g. "zucchini cooked"
     * @param estimatedGrams  AI estimate of the portion; null = no estimate, the user must enter it
     */
    public record Item(String detectedName, String searchTerm, Integer estimatedGrams) {
    }
}
