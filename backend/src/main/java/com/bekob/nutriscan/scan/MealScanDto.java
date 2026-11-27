package com.bekob.nutriscan.scan;

import java.util.List;

/**
 * Response of {@code POST /api/scan/meal}: what's on the plate and which USDA food each
 * item will use, but NOT the calories. The app shows this list for editing, then sends it
 * to {@code /api/nutrition/calculate}.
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
     * @param text   model that made the USDA search terms and picked the USDA entries
     *               (null if it was unavailable)
     */
    public record Models(String vision, String text) {
    }

    /**
     * @param detectedName    what the vision model called it, e.g. "roasted zucchini"
     * @param searchTerm      USDA-friendly term from the text model, e.g. "zucchini cooked"
     * @param estimatedGrams  AI estimate of the portion; null = no estimate, the user must enter it
     * @param usdaFdcId       the USDA food to use (null = no good match: the user should edit the name)
     * @param usdaDescription USDA's name for it, so the user can see what will be counted
     * @param matchedBy       "ai" = the text model chose among USDA results, "rule" = fallback rule, null = no match
     */
    public record Item(String detectedName, String searchTerm, Integer estimatedGrams,
                       Long usdaFdcId, String usdaDescription, String matchedBy) {
    }
}
