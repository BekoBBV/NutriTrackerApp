package com.bekob.nutriscan.ai;

import java.util.List;

/**
 * Text-only language model tasks. Like {@link VisionProvider}, services depend on this
 * interface, not on Cloudflare. (Phase 6 adds parsing a spoken meal description.)
 */
public interface TextParser {

    /**
     * Turns free food names ("roasted zucchini") into USDA-style search terms ("zucchini cooked").
     * Never adds amounts or calories.
     *
     * @return exactly one search term per input name, same order, plus the model ID used
     */
    SearchTermsResult toUsdaSearchTerms(List<String> foodNames);

    /** @param searchTerms same size and order as the input names */
    record SearchTermsResult(List<String> searchTerms, String model) {
    }
}
