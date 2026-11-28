package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.AiQuotaExceededException;
import com.bekob.nutriscan.common.ExternalApiException;

/** USDA and the text model are fakes: we test the lookup choice, scaling and totals, not the network. */
class NutritionServiceTest {

    /**
     * Text model fake. By default it changes nothing (search term = name, pick = USDA's first
     * entry), so the older tests below still describe the same behavior as before the AI matching.
     */
    static class FakeText implements TextParser {
        Map<String, String> terms = Map.of();
        List<Integer> picks; // null = always 0
        RuntimeException fail;
        final List<List<String>> askedTerms = new ArrayList<>();

        @Override
        public SearchTermsResult toUsdaSearchTerms(List<String> names) {
            askedTerms.add(names);
            if (fail != null) {
                throw fail;
            }
            return new SearchTermsResult(names.stream().map(n -> terms.getOrDefault(n, n)).toList(), "text-model");
        }

        @Override
        public PickResult pickBestOptions(List<PickQuestion> questions) {
            if (fail != null) {
                throw fail;
            }
            return new PickResult(picks != null ? picks : questions.stream().map(q -> 0).toList(), "text-model");
        }

        @Override
        public MealTextResult parseMealText(String text) {
            throw new UnsupportedOperationException();
        }
    }

    private static final UsdaFood RICE = new UsdaFood(2708408, "Rice, white, cooked, no added fat", "Survey (FNDDS)",
            129.0, 2.67, 27.99, 0.28, null);
    private static final UsdaFood CHICKEN = new UsdaFood(2705968, "Chicken breast, grilled without sauce, skin not eaten",
            "Survey (FNDDS)", 176.0, 29.62, 0.0, 5.45, 0.0);

    private final UsdaClient usda = mock(UsdaClient.class);
    private final FakeText text = new FakeText();
    private final NutritionService service = new NutritionService(usda, new UsdaFoodMatcher(text, usda));

    @Test
    void scalesEachFoodToItsGramsAndSumsTotals() {
        when(usda.search("rice white cooked")).thenReturn(List.of(RICE));
        when(usda.search("chicken breast grilled")).thenReturn(List.of(CHICKEN));

        CalculationDto result = service.calculate(List.of(
                new CalculateRequest.Item("rice white cooked", 200.0, null, null),
                new CalculateRequest.Item("chicken breast grilled", 150.0, null, null)));

        NutritionItemDto rice = result.items().get(0);
        assertThat(rice.found()).isTrue();
        assertThat(rice.usdaDescription()).isEqualTo("Rice, white, cooked, no added fat");
        assertThat(rice.kcal()).isEqualTo(258.0);       // 129 * 2
        assertThat(rice.per100()).as("unscaled, for POST /api/log")
                .isEqualTo(new Per100(129.0, 2.67, 27.99, 0.28, null));
        assertThat(rice.sugarG()).as("USDA doesn't list it").isNull();
        assertThat(result.items().get(1).kcal()).isEqualTo(264.0); // 176 * 1.5
        assertThat(result.totals().kcal()).isEqualTo(522.0);
        assertThat(result.totals().proteinG()).isEqualTo(49.7);  // 5.3 + 44.4 (rounded per item first)
        assertThat(result.source()).isEqualTo("USDA FoodData Central");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void usesTheExactFoodPickedDuringTheScanWithoutSearching() {
        when(usda.getFood(2708408L)).thenReturn(Optional.of(RICE));

        CalculationDto result = service.calculate(List.of(new CalculateRequest.Item("rice white cooked", 100.0, 2708408L, "rice white cooked")));

        assertThat(result.items().getFirst().usdaFdcId()).isEqualTo(2708408L);
        assertThat(result.items().getFirst().kcal()).isEqualTo(129.0);
        verify(usda, never()).search(anyString());
    }

    @Test
    void editedNameIsSearchedInsteadOfUsingTheOldPick() {
        // Code review finding: the user changed "rice white cooked" to "rice brown cooked" but the
        // app still sent the white-rice ID. The new name must win.
        UsdaFood brown = new UsdaFood(2708411, "Rice, brown, cooked, no added fat", "Survey (FNDDS)", 122.0, 2.7, 25.6, 1.0, null);
        when(usda.search("rice brown cooked")).thenReturn(List.of(brown));

        CalculationDto result = service.calculate(List.of(
                new CalculateRequest.Item("rice brown cooked", 100.0, 2708408L, "rice white cooked")));

        assertThat(result.items().getFirst().usdaDescription()).isEqualTo("Rice, brown, cooked, no added fat");
        verify(usda, never()).getFood(2708408L);
    }

    @Test
    void anIdWithoutPickedForIsNotTrusted() {
        when(usda.search("rice white cooked")).thenReturn(List.of(RICE));

        service.calculate(List.of(new CalculateRequest.Item("rice white cooked", 100.0, 2708408L, null)));

        verify(usda, never()).getFood(2708408L);
    }

    @Test
    void unknownPickedIdFallsBackToANameSearchWithAWarning() {
        when(usda.getFood(999L)).thenReturn(Optional.empty());
        when(usda.search("rice white cooked")).thenReturn(List.of(RICE));

        CalculationDto result = service.calculate(List.of(new CalculateRequest.Item("rice white cooked", 100.0, 999L, "rice white cooked")));

        assertThat(result.items().getFirst().usdaFdcId()).isEqualTo(2708408L);
        assertThat(result.warnings()).singleElement().asString().contains("999");
    }

    @Test
    void unknownFoodIsReportedButDoesNotFailTheOthers() {
        when(usda.search("rice white cooked")).thenReturn(List.of(
                new UsdaFood(1, "Rice, white, cooked", "SR Legacy", 130.0, 2.4, 28.6, 0.2, null)));
        when(usda.search("unicorn steak")).thenReturn(List.of());

        CalculationDto result = service.calculate(List.of(
                new CalculateRequest.Item("unicorn steak", 100.0, null, null),
                new CalculateRequest.Item("rice white cooked", 100.0, null, null)));

        assertThat(result.items().get(0).found()).isFalse();
        assertThat(result.items().get(0).kcal()).isNull();
        assertThat(result.totals().kcal()).isEqualTo(130.0);
        assertThat(result.warnings()).singleElement().asString().contains("unicorn steak");
    }

    // ---- Phase 8 code review: renamed foods are matched like the meal scan ----

    private static final UsdaFood BANANA_POWDER = new UsdaFood(1, "Bananas, dehydrated, or banana powder", "SR Legacy", 346.0, 3.9, 88.3, 1.8, 47.3);
    private static final UsdaFood BANANA_RAW = new UsdaFood(2, "Banana, raw", "SR Legacy", 97.0, 0.7, 23.0, 0.3, 15.8);

    @Test
    void aRenamedFoodGetsAnAiSearchTermAndAnAiPick() {
        // Live 2026-11-28: the rule alone chose banana powder (346 kcal) for "banana".
        text.terms = Map.of("banana", "banana raw");
        text.picks = List.of(1);
        when(usda.search("banana raw")).thenReturn(List.of(BANANA_POWDER, BANANA_RAW));

        CalculationDto result = service.calculate(List.of(new CalculateRequest.Item("banana", 120.0, null, null)));

        assertThat(result.items().getFirst().name()).isEqualTo("banana");           // the user's name stays
        assertThat(result.items().getFirst().usdaDescription()).isEqualTo("Banana, raw");
        assertThat(result.items().getFirst().kcal()).isEqualTo(116.4);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void foodsStillPickedFromTheScanCostNoAi() {
        when(usda.getFood(2708408L)).thenReturn(Optional.of(RICE));

        service.calculate(List.of(new CalculateRequest.Item("rice white cooked", 100.0, 2708408L, "rice white cooked")));

        assertThat(text.askedTerms).isEmpty();
    }

    @Test
    void aUsedUpQuotaFallsBackToTheRuleInsteadOfFailing() {
        text.fail = new AiQuotaExceededException("limit");
        when(usda.search("banana")).thenReturn(List.of(BANANA_POWDER, BANANA_RAW));

        CalculationDto result = service.calculate(List.of(new CalculateRequest.Item("banana", 100.0, null, null)));

        assertThat(result.items().getFirst().found()).isTrue();
        assertThat(result.warnings()).contains(NutritionService.QUOTA_FALLBACK_WARNING);
    }

    @Test
    void anUnavailableTextModelFallsBackToTheRuleWithAWarning() {
        text.fail = new ExternalApiException("busy");
        when(usda.search("banana")).thenReturn(List.of(BANANA_RAW));

        CalculationDto result = service.calculate(List.of(new CalculateRequest.Item("banana", 100.0, null, null)));

        assertThat(result.items().getFirst().usdaDescription()).isEqualTo("Banana, raw");
        assertThat(result.warnings()).anyMatch(w -> w.startsWith("Food names could not be optimized"));
    }

    @Test
    void anUnreachableUsdaIsStillAnErrorForCalculate() {
        when(usda.search(anyString())).thenThrow(new ExternalApiException("USDA down"));

        assertThatThrownBy(() -> service.calculate(List.of(new CalculateRequest.Item("banana", 100.0, null, null))))
                .isInstanceOf(ExternalApiException.class);
    }

    @Test
    void atMostFiveRenamedFoodsUseTheAiPerCalculate() {
        when(usda.search(anyString())).thenReturn(List.of(BANANA_RAW));
        List<CalculateRequest.Item> seven = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            seven.add(new CalculateRequest.Item("food " + i, 100.0, null, null));
        }

        CalculationDto result = service.calculate(seven);

        assertThat(text.askedTerms).singleElement().asList().hasSize(NutritionService.MAX_AI_MATCHED);
        assertThat(result.items()).allMatch(NutritionItemDto::found);   // the other 2 by the rule
        assertThat(result.warnings()).contains(NutritionService.AI_CAP_WARNING);
    }
}
