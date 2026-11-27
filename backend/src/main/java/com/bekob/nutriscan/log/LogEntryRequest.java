package com.bekob.nutriscan.log;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.bekob.nutriscan.nutrition.Per100;

import static com.bekob.nutriscan.nutrition.CalculateRequest.NO_CONTROL_CHARS;

/**
 * Body of {@code POST /api/log}. The client sends PER-100 values and the amount;
 * the SERVER calculates what was eaten, so totals are always computed the same way.
 *
 * @param mealType optional: if missing, the server picks one from the user's local time
 * @param aiModel  which AI model was involved (e.g. the vision model for a label), or null
 */
public record LogEntryRequest(
        @NotBlank @Size(max = 200) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String name,
        @Size(max = 200) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String brand,
        @Size(max = 32) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String barcode,
        @NotNull Source source,
        @Size(max = 100) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String aiModel,
        @Positive Long usdaFdcId,
        MealType mealType,
        @NotNull @Positive @DecimalMax("5000") Double amount,
        @NotNull @Pattern(regexp = "g|ml", message = "must be \"g\" or \"ml\"") String unit,
        @NotNull @Valid Per100 per100) {
}
