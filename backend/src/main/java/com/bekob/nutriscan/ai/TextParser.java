package com.bekob.nutriscan.ai;

import java.util.List;

/**
 * Text-only language model tasks. Like {@link VisionProvider}, services depend on this
 * interface, not on Cloudflare.
 */
public interface TextParser {

    /**
     * Turns a typed meal description ("two eggs and a banana") into foods with ESTIMATED grams
     * ("egg" 100, "banana" 120). Never calories: those come from USDA after the user confirms.
     * Text that names no food gives an empty list.
     *
     * @return foods in the order they were mentioned, each food at most once, plus the model ID
     */
    MealTextResult parseMealText(String text);
    /**
     * Turns free food names ("roasted zucchini") into USDA-style search terms ("zucchini cooked").
     * Never adds amounts or calories.
     *
     * @return exactly one search term per input name, same order, plus the model ID used
     */
    SearchTermsResult toUsdaSearchTerms(List<String> foodNames);

    /**
     * For each food, picks which of the given database entries matches it best.
     * The model only CHOOSES among real entries; it never writes a name or a number itself.
     *
     * @return one index per question (into its options), or -1 if no option fits; same order
     */
    PickResult pickBestOptions(List<PickQuestion> questions);

    /** @param searchTerms same size and order as the input names */
    record SearchTermsResult(List<String> searchTerms, String model) {
    }

    /**
     * @param food    what the food is, e.g. "pan-seared chicken breast with sauce"
     * @param options candidate entries, e.g. USDA descriptions
     */
    record PickQuestion(String food, List<String> options) {
    }

    /** @param picks one per question: index into its options, or -1 for "none fits" */
    record PickResult(List<Integer> picks, String model) {
    }

    /** @param grams estimated weight, or null if the model gave none */
    record FoodAmount(String name, Integer grams) {
    }

    record MealTextResult(List<FoodAmount> foods, String model) {
    }
}
