package com.bekob.nutriscan.nutrition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.bekob.nutriscan.common.AiQuotaExceededException;

/**
 * Confirmed foods + grams -> nutrition from USDA, scaled in Java. The numbers always come from
 * USDA; AI is only used to FIND the right USDA entry for foods the user renamed or added by hand
 * (the same matching as the meal scan, see {@link UsdaFoodMatcher}). Unchanged foods reuse the
 * entry picked during the scan, so recalculating them costs no AI quota.
 */
@Service
public class NutritionService {

    static final String SOURCE = "USDA FoodData Central";

    private static final Logger log = LoggerFactory.getLogger(NutritionService.class);

    /**
     * At most this many renamed foods per Calculate go through the AI (about 5 neurons each). Normal use
     * is 1-3; the cap keeps an extracted app key from burning the daily quota via Calculate
     * (with 10 calculations/min per IP: at most ~250 neurons/min, less than the scans allow).
     */
    static final int MAX_AI_MATCHED = 5;
    static final String AI_CAP_WARNING =
            "Only the first " + MAX_AI_MATCHED + " renamed foods were matched by AI; please check the USDA names of the others.";
    static final String QUOTA_FALLBACK_WARNING =
            "Today's free AI limit is used up, so renamed foods were matched by a simple rule; please check the USDA names.";

    private final UsdaClient usdaClient;
    private final UsdaFoodMatcher foodMatcher;

    public NutritionService(UsdaClient usdaClient, UsdaFoodMatcher foodMatcher) {
        this.usdaClient = usdaClient;
        this.foodMatcher = foodMatcher;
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
        Map<Integer, Optional<UsdaFood>> matchedByName = matchRenamedFoods(items, warnings);

        for (int i = 0; i < items.size(); i++) {
            CalculateRequest.Item item = items.get(i);
            String name = item.name().strip();
            double grams = item.grams();
            Optional<UsdaFood> match = item.pickStillValid() ? findPicked(item, name, warnings) : matchedByName.get(i);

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
     * The exact USDA food picked during the meal scan (its ID was sent AND the name is still the one
     * it was picked for). If USDA no longer knows that ID: a name search with the free rule (the
     * name is already a USDA search term from the scan).
     */
    private Optional<UsdaFood> findPicked(CalculateRequest.Item item, String name, List<String> warnings) {
        Optional<UsdaFood> picked = usdaClient.getFood(item.usdaFdcId()).filter(f -> f.kcal() != null);
        if (picked.isPresent()) {
            return picked;
        }
        warnings.add("USDA food " + item.usdaFdcId() + " is not available; searched for \"" + name + "\" instead.");
        return UsdaMatcher.pickBest(name, usdaClient.search(name));
    }

    /**
     * All foods without a valid scan pick (renamed, added by hand, or never matched), in ONE batch:
     * AI search terms + AI pick among the real USDA entries, like the meal scan. If the daily AI
     * quota is used up, Calculate must still work: the free rule takes over, with a warning.
     * An unreachable USDA is still an error (502): without USDA there are no values to show.
     *
     * @return item index -> chosen food (empty = no match)
     */
    private Map<Integer, Optional<UsdaFood>> matchRenamedFoods(List<CalculateRequest.Item> items, List<String> warnings) {
        List<Integer> indexes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).pickStillValid()) {
                indexes.add(i);
                names.add(items.get(i).name().strip());
            }
        }
        Map<Integer, Optional<UsdaFood>> found = new HashMap<>();
        if (names.isEmpty()) {
            return found;
        }
        int viaAi = Math.min(names.size(), MAX_AI_MATCHED);
        try {
            List<UsdaFoodMatcher.Match> matches = foodMatcher.match(names.subList(0, viaAi), warnings, false).matches();
            for (int k = 0; k < viaAi; k++) {
                found.put(indexes.get(k), Optional.ofNullable(matches.get(k).food()));
            }
        } catch (AiQuotaExceededException e) {
            log.warn("AI quota used up during calculate, matching renamed foods by the rule");
            warnings.add(QUOTA_FALLBACK_WARNING);
            viaAi = 0;
        }
        if (viaAi > 0 && viaAi < names.size()) {
            warnings.add(AI_CAP_WARNING);
        }
        // The rest (over the cap, or all of them without quota): the free rule.
        for (int k = viaAi; k < names.size(); k++) {
            found.put(indexes.get(k), UsdaMatcher.pickBest(names.get(k), usdaClient.search(names.get(k))));
        }
        return found;
    }

    private static double orZero(Double v) {
        return v == null ? 0 : v;
    }
}
