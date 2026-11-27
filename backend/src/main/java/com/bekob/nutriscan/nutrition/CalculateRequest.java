package com.bekob.nutriscan.nutrition;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/nutrition/calculate}: the foods the user CONFIRMED, with grams.
 * Bean Validation rejects nonsense before any USDA call is made.
 */
public record CalculateRequest(
        @NotEmpty @Size(max = 20) List<@Valid @NotNull Item> items) {

    /**
     * @param name      USDA search term, e.g. "rice white cooked" (from the meal scan or typed by the user)
     * @param grams     amount eaten
     * @param usdaFdcId optional: the USDA food chosen during the meal scan. The app sends it while the
     *                  user keeps the scanned name and leaves it out after an edit, so the name is searched.
     */
    public record Item(
            @NotBlank @Size(max = 100) String name,
            @NotNull @Positive @DecimalMax("5000") Double grams,
            @Positive Long usdaFdcId) {
    }
}
