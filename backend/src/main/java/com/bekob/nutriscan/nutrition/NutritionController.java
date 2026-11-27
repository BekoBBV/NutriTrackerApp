package com.bekob.nutriscan.nutrition;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nutrition from the verified source (USDA FoodData Central). No AI involved here.
 */
@RestController
@RequestMapping("/api/nutrition")
public class NutritionController {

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
    @PostMapping("/calculate")
    public CalculationDto calculate(@Valid @RequestBody CalculateRequest request) {
        return nutritionService.calculate(request.items());
    }
}
