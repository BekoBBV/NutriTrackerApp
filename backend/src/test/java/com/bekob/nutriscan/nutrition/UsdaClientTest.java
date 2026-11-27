package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Parses REAL USDA search responses saved on 2026-11-27 (see test resources /usda). */
class UsdaClientTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private JsonNode fixture(String name) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/usda/" + name)) {
            return jsonMapper.readTree(in);
        }
    }

    @Test
    void readsPer100gNutrientsFromASurveyFood() throws Exception {
        List<UsdaFood> foods = UsdaClient.parseSearch(fixture("search-spinach-creamed.json"));

        assertThat(foods).hasSize(5);
        UsdaFood first = foods.getFirst();
        assertThat(first.fdcId()).isEqualTo(2709628L);
        assertThat(first.description()).isEqualTo("Spinach, creamed");
        assertThat(first.dataType()).isEqualTo("Survey (FNDDS)");
        assertThat(first.kcal()).isEqualTo(90.0);
        assertThat(first.proteinG()).isEqualTo(2.39);
        assertThat(first.fatG()).isEqualTo(6.09);
        assertThat(first.carbsG()).isEqualTo(6.11);
    }

    @Test
    void foundationFoodsFallBackToAtwaterEnergy() throws Exception {
        // Foundation foods have no nutrient 1008; energy is under 2047 (Atwater general factors).
        UsdaFood spinach = UsdaClient.parseSearch(fixture("search-foundation-spinach-baby.json")).getFirst();

        assertThat(spinach.dataType()).isEqualTo("Foundation");
        assertThat(spinach.kcal()).isEqualTo(26.6);
        assertThat(spinach.proteinG()).isEqualTo(2.85);
    }

    @Test
    void readsTheDifferentNutrientShapeOfFoodById() throws Exception {
        // /food/{fdcId} uses {"nutrient": {"id": 1008}, "amount": 129} instead of nutrientId/value.
        UsdaFood rice = UsdaClient.toFood(fixture("food-2708408-rice-white-cooked.json"));

        assertThat(rice.fdcId()).isEqualTo(2708408L);
        assertThat(rice.description()).isEqualTo("Rice, white, cooked, no added fat");
        assertThat(rice.kcal()).isEqualTo(129.0);
        assertThat(rice.proteinG()).isEqualTo(2.67);
        assertThat(rice.fatG()).isEqualTo(0.28);
        assertThat(rice.carbsG()).isEqualTo(28.0);
        assertThat(rice.sugarG()).isEqualTo(0.05);
    }

    @Test
    void emptyOrMissingResponseGivesNoFoods() {
        assertThat(UsdaClient.parseSearch(null)).isEmpty();
        assertThat(UsdaClient.parseSearch(jsonMapper.readTree("{\"foods\": []}"))).isEmpty();
    }
}
