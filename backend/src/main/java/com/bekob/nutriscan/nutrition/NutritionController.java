package com.bekob.nutriscan.nutrition;

import java.util.List;
import java.util.regex.Pattern;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bekob.nutriscan.common.BadInputException;

/**
 * Nutrition from the verified source (USDA FoodData Central). No AI involved here.
 */
@RestController
@RequestMapping("/api/nutrition")
public class NutritionController {

    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}");

    private final NutritionService nutritionService;

    public NutritionController(NutritionService nutritionService) {
        this.nutritionService = nutritionService;
    }

    /**
     * Calculates nutrition for the foods the user confirmed after a meal scan.
     *
     * <p>Request: {@code {"items": [{"name": "rice white cooked", "grams": 200}, ...]}}
     * <br>Response: per item (scaled to the grams, plus which USDA food was used) and totals.
     */
    /**
     * Manual search (Phase 7): {@code GET /api/nutrition/search?q=oatmeal} -> up to 10 USDA foods with
     * values per 100 g. The app searches when the user presses Search, not on every letter.
     */
    @GetMapping("/search")
    public List<FoodSearchItem> search(@RequestParam("q") String query) {
        String q = query.strip();
        if (q.length() < 2 || q.length() > 100 || CONTROL_CHARS.matcher(q).find()) {
            throw new BadInputException("Search for 2 to 100 characters, e.g. \"oatmeal\".");
        }
        return nutritionService.search(q);
    }

    @PostMapping("/calculate")
    public CalculationDto calculate(@Valid @RequestBody CalculateRequest request) {
        return nutritionService.calculate(request.items());
    }
}
