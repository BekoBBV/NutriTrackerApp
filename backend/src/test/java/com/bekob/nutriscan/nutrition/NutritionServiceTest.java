package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** USDA is mocked: we test the lookup choice, scaling and totals, not the network. */
class NutritionServiceTest {

    private static final UsdaFood RICE = new UsdaFood(2708408, "Rice, white, cooked, no added fat", "Survey (FNDDS)",
            129.0, 2.67, 27.99, 0.28, null);
    private static final UsdaFood CHICKEN = new UsdaFood(2705968, "Chicken breast, grilled without sauce, skin not eaten",
            "Survey (FNDDS)", 176.0, 29.62, 0.0, 5.45, 0.0);

    private final UsdaClient usda = mock(UsdaClient.class);
    private final NutritionService service = new NutritionService(usda);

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
}
