package com.bekob.nutriscan.nutrition;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer only: request validation and the JSON shape. The service is a mock. */
@WebMvcTest(NutritionController.class)
class NutritionControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    NutritionService nutritionService;

    @Test
    void calculatesConfirmedItems() throws Exception {
        when(nutritionService.calculate(any())).thenReturn(new CalculationDto("USDA FoodData Central",
                List.of(new NutritionItemDto("rice white cooked", 200, true, 2708408L, "Rice, white, cooked, no added fat",
                        "Survey (FNDDS)", 258.0, 5.3, 56.0, 0.6, null,
                        new Per100(129.0, 2.67, 27.99, 0.28, null))),
                new CalculationDto.Totals(258.0, 5.3, 56.0, 0.6), List.of()));

        mockMvc.perform(post("/api/nutrition/calculate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"name\": \"rice white cooked\", \"grams\": 200}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("USDA FoodData Central"))
                .andExpect(jsonPath("$.items[0].usdaDescription").value("Rice, white, cooked, no added fat"))
                .andExpect(jsonPath("$.totals.kcal").value(258.0))
                .andExpect(jsonPath("$.items[0].per100.kcal").value(129.0));
    }

    @Test
    void rejectsInvalidItemsWithFieldMessages() throws Exception {
        mockMvc.perform(post("/api/nutrition/calculate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"name\": \"\", \"grams\": -5}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_INPUT"))
                .andExpect(jsonPath("$.message").value(containsString("items[0].grams")))
                .andExpect(jsonPath("$.message").value(containsString("items[0].name")));
        verify(nutritionService, never()).calculate(any());
    }

    @Test
    void rejectsControlCharactersThatCouldForgeLogLines() throws Exception {
        mockMvc.perform(post("/api/nutrition/calculate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"name\": \"rice\\n2026-11-27 ERROR fake\", \"grams\": 100}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("must not contain control characters")));
        verify(nutritionService, never()).calculate(any());
    }

    @Test
    void rejectsEmptyListAndBrokenJson() throws Exception {
        mockMvc.perform(post("/api/nutrition/calculate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": []}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("items")));

        mockMvc.perform(post("/api/nutrition/calculate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\": [{\"name\": \"rice\", \"grams\": \"lots\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is not valid JSON for this endpoint."));
    }

    // ---- Phase 7: manual search ----

    @Test
    void searchReturnsUsdaFoodsWithValuesPer100() throws Exception {
        when(nutritionService.search("oatmeal")).thenReturn(List.of(
                new FoodSearchItem(173904, "Cereals, oats, regular and quick, not fortified, dry", "SR Legacy",
                        new Per100(379.0, 13.2, 67.7, 6.5, 1.0))));

        mockMvc.perform(get("/api/nutrition/search").param("q", "  oatmeal "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fdcId").value(173904))
                .andExpect(jsonPath("$[0].per100.kcal").value(379.0));
    }

    @Test
    void searchRejectsTooShortOrControlCharacters() throws Exception {
        for (String q : List.of("a", " ", "oat\nmeal", "x".repeat(101))) {
            mockMvc.perform(get("/api/nutrition/search").param("q", q))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_INPUT"));
        }
        verify(nutritionService, never()).search(any());
    }
}
