package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

/** USDA is mocked: we test the matching, scaling and totals, not the network. */
class NutritionServiceTest {

    private final UsdaClient usda = mock(UsdaClient.class);
    private final NutritionService service = new NutritionService(usda);

    @Test
    void scalesEachFoodToItsGramsAndSumsTotals() {
        when(usda.search("rice white cooked")).thenReturn(List.of(
                new UsdaFood(2708408, "Rice, white, cooked, no added fat", "Survey (FNDDS)", 129.0, 2.67, 27.99, 0.28, null)));
        when(usda.search("chicken breast grilled")).thenReturn(List.of(
                new UsdaFood(2705968, "Chicken breast, grilled without sauce, skin not eaten", "Survey (FNDDS)", 176.0, 29.62, 0.0, 5.45, 0.0)));

        CalculationDto result = service.calculate(List.of(
                new CalculateRequest.Item("rice white cooked", 200.0),
                new CalculateRequest.Item("chicken breast grilled", 150.0)));

        NutritionItemDto rice = result.items().get(0);
        assertThat(rice.found()).isTrue();
        assertThat(rice.usdaDescription()).isEqualTo("Rice, white, cooked, no added fat");
        assertThat(rice.kcal()).isEqualTo(258.0);       // 129 * 2
        assertThat(rice.sugarG()).as("USDA doesn't list it").isNull();
        assertThat(result.items().get(1).kcal()).isEqualTo(264.0); // 176 * 1.5
        assertThat(result.totals().kcal()).isEqualTo(522.0);
        assertThat(result.totals().proteinG()).isEqualTo(49.7);  // 5.3 + 44.4 (rounded per item first)
        assertThat(result.source()).isEqualTo("USDA FoodData Central");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void unknownFoodIsReportedButDoesNotFailTheOthers() {
        when(usda.search("rice white cooked")).thenReturn(List.of(
                new UsdaFood(1, "Rice, white, cooked", "SR Legacy", 130.0, 2.4, 28.6, 0.2, null)));
        when(usda.search("unicorn steak")).thenReturn(List.of());

        CalculationDto result = service.calculate(List.of(
                new CalculateRequest.Item("unicorn steak", 100.0),
                new CalculateRequest.Item("rice white cooked", 100.0)));

        assertThat(result.items().get(0).found()).isFalse();
        assertThat(result.items().get(0).kcal()).isNull();
        assertThat(result.totals().kcal()).isEqualTo(130.0);
        assertThat(result.warnings()).singleElement().asString().contains("unicorn steak");
    }
}
