package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Real USDA rankings seen live on 2026-11-27, reduced to what the matcher looks at. */
class UsdaMatcherTest {

    private static UsdaFood food(long id, String description, Double kcal) {
        return new UsdaFood(id, description, "Survey (FNDDS)", kcal, 1.0, 1.0, 1.0, null);
    }

    @Test
    void prefersAFoodThatContainsAllWordsOverUsdasTopResult() {
        // Live USDA result for "roasted zucchini": zucchini bread came first.
        List<UsdaFood> candidates = List.of(
                food(1, "Bread, zucchini", 306.0),
                food(2, "Muffin, zucchini", 306.0),
                food(3, "Squash, summer, zucchini, includes skin, cooked, boiled, drained, without salt", 15.0));

        assertThat(UsdaMatcher.pickBest("zucchini cooked", candidates)).hasValueSatisfying(f -> assertThat(f.fdcId()).isEqualTo(3));
    }

    @Test
    void keepsUsdaOrderAmongFullMatches() {
        // Both contain "spinach" and "creamed"; USDA ranks the real dish above baby food.
        List<UsdaFood> candidates = List.of(
                food(2709628, "Spinach, creamed", 90.0),
                food(170941, "Babyfood, vegetables, spinach, creamed, strained", 37.0));

        assertThat(UsdaMatcher.pickBest("spinach creamed", candidates)).hasValueSatisfying(f -> assertThat(f.fdcId()).isEqualTo(2709628));
    }

    @Test
    void fallsBackToTopResultWhenNothingContainsAllWords() {
        List<UsdaFood> candidates = List.of(food(1, "Rice, white, cooked, no added fat", 129.0));

        assertThat(UsdaMatcher.pickBest("jasmine rice steamed", candidates)).hasValueSatisfying(f -> assertThat(f.fdcId()).isEqualTo(1));
    }

    @Test
    void skipsFoodsWithoutKcalAndReturnsEmptyWhenNothingIsUsable() {
        List<UsdaFood> candidates = List.of(food(1, "Rice, white, cooked", null), food(2, "Rice, white, cooked, no added fat", 129.0));

        assertThat(UsdaMatcher.pickBest("rice white cooked", candidates)).hasValueSatisfying(f -> assertThat(f.fdcId()).isEqualTo(2));
        assertThat(UsdaMatcher.pickBest("rice", List.of(food(1, "Rice", null)))).isEmpty();
        assertThat(UsdaMatcher.pickBest("rice", List.of())).isEmpty();
    }

    @Test
    void wordsIgnoresCaseCommasAndSimplePlurals() {
        assertThat(UsdaMatcher.words("Egg, whole, cooked, hard-boiled")).contains("egg", "hard", "boiled");
        assertThat(UsdaMatcher.words("eggs boiled")).containsExactlyInAnyOrder("egg", "boiled");
        assertThat(UsdaMatcher.words("Swiss cheese")).as("'ss' is not a plural").contains("swiss");
    }
}
