package com.bekob.nutriscan.nutrition;

/**
 * Plain nutrition arithmetic, done in Java and never by the AI.
 */
public final class NutritionMath {

    /** 1 kcal = 4.184 kJ (the thermochemical calorie, used on EU food labels). */
    public static final double KJ_PER_KCAL = 4.184;

    /** Atwater factors: energy per gram of each macronutrient. */
    public static final double KCAL_PER_G_CARBS = 4;
    public static final double KCAL_PER_G_PROTEIN = 4;
    public static final double KCAL_PER_G_FAT = 9;

    private NutritionMath() {
    }

    /** Converts kilojoules to kilocalories, rounded to 1 decimal (74 kJ -> 17.7 kcal). */
    public static double kjToKcal(double kj) {
        return round1(kj / KJ_PER_KCAL);
    }

    /**
     * Rough energy estimate from the macros (Atwater: 4/4/9 kcal per gram).
     * Used only as a sanity check on what a label prints, never as the stored value:
     * fiber, alcohol or sweeteners can make the real value legitimately differ.
     */
    public static double estimateKcalFromMacros(double carbsG, double proteinG, double fatG) {
        return round1(carbsG * KCAL_PER_G_CARBS + proteinG * KCAL_PER_G_PROTEIN + fatG * KCAL_PER_G_FAT);
    }

    /**
     * Scales a per-100 g value to the amount eaten: 130 kcal/100 g * 200 g = 260 kcal.
     * Returns null when the source value is unknown (unknown stays unknown, never 0).
     */
    public static Double scale(Double per100, double grams) {
        return per100 == null ? null : round1(per100 * grams / 100.0);
    }

    public static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
