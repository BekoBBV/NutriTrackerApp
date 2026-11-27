package com.bekob.nutriscan.nutrition;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Nutrition per 100 g (or 100 ml), as a label or USDA states it. null = unknown (not 0).
 *
 * <p>Limits: nothing has more than 900 kcal or 100 g of a macro per 100 g (pure fat is ~900),
 * so larger values are typos.
 */
public record Per100(
        @NotNull @PositiveOrZero @DecimalMax("950") Double kcal,
        @PositiveOrZero @DecimalMax("100") Double proteinG,
        @PositiveOrZero @DecimalMax("100") Double carbsG,
        @PositiveOrZero @DecimalMax("100") Double fatG,
        @PositiveOrZero @DecimalMax("100") Double sugarG) {
}
