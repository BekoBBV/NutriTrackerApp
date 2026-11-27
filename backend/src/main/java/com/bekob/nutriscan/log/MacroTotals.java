package com.bekob.nutriscan.log;

import java.util.Collection;

import com.bekob.nutriscan.nutrition.NutritionMath;

/** Sum of kcal and macros over some entries (a meal, a day). Unknown macros count as 0. */
public record MacroTotals(double kcal, double proteinG, double carbsG, double fatG) {

    static MacroTotals of(Collection<FoodEntry> entries) {
        double kcal = 0, protein = 0, carbs = 0, fat = 0;
        for (FoodEntry e : entries) {
            kcal += e.getKcal();
            protein += orZero(e.getProteinG());
            carbs += orZero(e.getCarbsG());
            fat += orZero(e.getFatG());
        }
        return new MacroTotals(NutritionMath.round1(kcal), NutritionMath.round1(protein),
                NutritionMath.round1(carbs), NutritionMath.round1(fat));
    }

    private static double orZero(Double v) {
        return v == null ? 0 : v;
    }
}
