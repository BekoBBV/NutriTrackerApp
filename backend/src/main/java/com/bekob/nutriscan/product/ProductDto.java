package com.bekob.nutriscan.product;

import java.util.List;

import com.bekob.nutriscan.nutrition.Per100;

/**
 * A packaged product found by its barcode. Values are what Open Food Facts lists, per 100 g or ml,
 * plus Java's plausibility check of them. Nothing here comes from AI.
 *
 * @param per100Unit    "g" or "ml" (from the pack size: a 250 ml can gives ml)
 * @param energyKj      kJ per 100, if listed (shown so the user can compare with the package)
 * @param suggestedKcal set only when the listed kcal is clearly wrong and the kJ AND the macros agree
 *                      on another value (e.g. Red Bull: 463 listed, 46.4 from kJ and macros); the app
 *                      offers it, the user decides
 * @param servings      ready amounts: "1 serving (250 ml)", "Whole pack (250 ml)", "100 ml"
 * @param source        always "Open Food Facts" (shown in the app; a community database)
 */
public record ProductDto(
        String barcode,
        String name,
        String brand,
        String per100Unit,
        Per100 per100,
        Double energyKj,
        Double suggestedKcal,
        List<Serving> servings,
        List<String> warnings,
        String source) {

    public record Serving(String label, double amount) {
    }
}
