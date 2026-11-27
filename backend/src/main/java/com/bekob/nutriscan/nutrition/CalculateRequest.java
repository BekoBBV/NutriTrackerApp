package com.bekob.nutriscan.nutrition;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/nutrition/calculate}: the foods the user CONFIRMED, with grams.
 * Bean Validation rejects nonsense before any USDA call is made.
 */
public record CalculateRequest(
        @NotEmpty @Size(max = 20) List<@Valid @NotNull Item> items) {

    /** No newlines/tabs etc. in names: they could forge log lines (security review). */
    public static final String NO_CONTROL_CHARS = "[^\\p{Cntrl}]*";

    /**
     * @param name      USDA search term, e.g. "rice white cooked" (from the meal scan or typed by the user)
     * @param grams     amount eaten
     * @param usdaFdcId optional: the USDA food chosen during the meal scan
     * @param pickedFor the search term that {@code usdaFdcId} was chosen for (the scan's searchTerm).
     *                  The ID is used only while {@code name} still equals it. If the user edited the
     *                  name, the server searches the new name instead, so an edit is never ignored
     *                  (code review: "brown rice" must not silently count white rice).
     */
    public record Item(
            @NotBlank @Size(max = 100) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String name,
            @NotNull @Positive @DecimalMax("5000") Double grams,
            @Positive Long usdaFdcId,
            @Size(max = 100) @Pattern(regexp = NO_CONTROL_CHARS, message = "must not contain control characters") String pickedFor) {

        /** True if the scan's USDA pick still belongs to this name. */
        public boolean pickStillValid() {
            return usdaFdcId != null && pickedFor != null && pickedFor.strip().equalsIgnoreCase(name.strip());
        }
    }
}
