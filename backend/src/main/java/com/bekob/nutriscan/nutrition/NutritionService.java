package com.bekob.nutriscan.nutrition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

/**
 * Confirmed foods + grams -> nutrition from USDA, scaled in Java.
 * No AI here: this is the "verified source" half of the meal flow.
 */
@Service
public class NutritionService {

    static final String SOURCE = "USDA FoodData Central";

    private final UsdaClient usdaClient;

    public NutritionService(UsdaClient usdaClient) {
        this.usdaClient = usdaClient;
    }

    /** Results shown in the manual search (Phase 7). */
    static final int SEARCH_RESULTS = 10;

    /**
     * Manual search: USDA foods for a name, with their values per 100 g, for the user to pick one.
     * Foods without a kcal value are left out (they could not be logged anyway).
     */
    public List<FoodSearchItem> search(String query) {
        return usdaClient.search(query, SEARCH_RESULTS).stream()
                .filter(f -> f.kcal() != null)
                .map(f -> new FoodSearchItem(f.fdcId(), f.description(), f.dataType(),
                        new Per100(f.kcal(), f.proteinG(), f.carbsG(), f.fatG(), f.sugarG())))
                .toList();
    }

    public CalculationDto calculate(List<CalculateRequest.Item> items) {
        List<NutritionItemDto> results = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        double kcal = 0, protein = 0, carbs = 0, fat = 0;

        for (CalculateRequest.Item item : items) {
            String name = item.name().strip();
            double grams = item.grams();
            Optional<UsdaFood> match = findFood(item, name, warnings);

            if (match.isEmpty()) {
                warnings.add("USDA has no match for \"" + name + "\". Try a simpler name (e.g. \"rice white cooked\").");
                results.add(new NutritionItemDto(name, grams, false, null, null, null, null, null, null, null, null, null));
                continue;
            }

            UsdaFood food = match.get();
            NutritionItemDto dto = new NutritionItemDto(name, grams, true,
                    food.fdcId(), food.description(), food.dataType(),
                    NutritionMath.scale(food.kcal(), grams),
                    NutritionMath.scale(food.proteinG(), grams),
                    NutritionMath.scale(food.carbsG(), grams),
                    NutritionMath.scale(food.fatG(), grams),
                    NutritionMath.scale(food.sugarG(), grams),
                    new Per100(food.kcal(), food.proteinG(), food.carbsG(), food.fatG(), food.sugarG()));
            results.add(dto);

            kcal += dto.kcal();                       // never null: the matcher requires kcal
            protein += orZero(dto.proteinG());
            carbs += orZero(dto.carbsG());
            fat += orZero(dto.fatG());
        }

        CalculationDto.Totals totals = new CalculationDto.Totals(
                NutritionMath.round1(kcal), NutritionMath.round1(protein),
                NutritionMath.round1(carbs), NutritionMath.round1(fat));
        return new CalculationDto(SOURCE, List.copyOf(results), totals, List.copyOf(warnings));
    }

    /**
     * The USDA food for one item: the exact one picked during the meal scan if its ID was sent AND
     * the name is still the one it was picked for; otherwise a name search with the fallback rule
     * (no AI here, so recalculating is free).
     */
    private Optional<UsdaFood> findFood(CalculateRequest.Item item, String name, List<String> warnings) {
        if (item.pickStillValid()) {
            Optional<UsdaFood> picked = usdaClient.getFood(item.usdaFdcId()).filter(f -> f.kcal() != null);
            if (picked.isPresent()) {
                return picked;
            }
            warnings.add("USDA food " + item.usdaFdcId() + " is not available; searched for \"" + name + "\" instead.");
        }
        return UsdaMatcher.pickBest(name, usdaClient.search(name));
    }

    private static double orZero(Double v) {
        return v == null ? 0 : v;
    }
}
