package com.bekob.nutriscan.product;

import java.util.ArrayList;
import java.util.List;

import com.bekob.nutriscan.nutrition.NutritionMath;

/**
 * Plausibility check of the energy value Open Food Facts lists, done in Java (never by AI).
 *
 * <p>Why: Open Food Facts is filled in by volunteers. Checked live on 2026-11-28, Red Bull (90162602)
 * was listed with 463 kcal per 100 ml, while the same entry says 194 kJ (= 46.4 kcal) and 11 g of
 * sugar (= 44 kcal). Taken blindly, one can would be logged as 1,158 kcal instead of 116.
 *
 * <p>Rules (same thresholds as the label scan): kJ and kcal must agree within 2 kcal; kcal and the
 * 4/4/9 macro estimate are "far apart" when they differ by more than 15 kcal AND more than 25 %.
 * We only SUGGEST a fix when two independent values (kJ and macros) agree against the listed kcal;
 * otherwise we just warn. The user always sees the package and decides.
 */
final class EnergyCheck {

    static final double KJ_KCAL_TOLERANCE = 2.0;
    static final double MACRO_MIN_KCAL = 15.0;
    static final double MACRO_MIN_RATIO = 0.25;

    /** @param kcal energy to use (listed, or converted from kJ); null if unknown */
    record Result(Double kcal, Double suggestedKcal, List<String> warnings) {
    }

    private EnergyCheck() {
    }

    static Result check(Double kcal, Double kj, Double proteinG, Double carbsG, Double fatG, String unit) {
        List<String> warnings = new ArrayList<>();
        Double macroKcal = proteinG == null || carbsG == null || fatG == null ? null
                : NutritionMath.estimateKcalFromMacros(carbsG, proteinG, fatG);

        if (kcal == null) {
            if (kj == null) {
                warnings.add("Open Food Facts has no energy value for this product. Enter the kcal from the package.");
                return new Result(null, null, warnings);
            }
            double converted = NutritionMath.kjToKcal(kj);
            warnings.add("Open Food Facts lists only kJ; converted in code (" + fmt(kj) + " kJ ÷ 4.184 = "
                    + fmt(converted) + " kcal).");
            return new Result(converted, null, warnings);
        }

        if (kj != null && Math.abs(NutritionMath.kjToKcal(kj) - kcal) > KJ_KCAL_TOLERANCE) {
            double fromKj = NutritionMath.kjToKcal(kj);
            if (macroKcal != null && farApart(kcal, macroKcal) && !farApart(fromKj, macroKcal)) {
                warnings.add("Open Food Facts lists " + fmt(kcal) + " kcal per 100 " + unit + ", but its " + fmt(kj)
                        + " kJ (= " + fmt(fromKj) + " kcal) and its macros (about " + fmt(macroKcal)
                        + " kcal) both point to " + fmt(fromKj) + " kcal. The kcal value is probably a typo; check the package.");
                return new Result(kcal, fromKj, warnings);
            }
            warnings.add("kJ and kcal in Open Food Facts don't match (" + fmt(kj) + " kJ ≈ " + fmt(fromKj)
                    + " kcal, listed " + fmt(kcal) + " kcal). Check the package.");
            return new Result(kcal, null, warnings);
        }

        if (macroKcal != null && farApart(kcal, macroKcal)) {
            warnings.add("These values look inconsistent: " + fmt(kcal) + " kcal listed, but the macros suggest about "
                    + fmt(macroKcal) + " kcal. Check the package.");
        }
        return new Result(kcal, null, warnings);
    }

    static boolean farApart(double a, double b) {
        double diff = Math.abs(a - b);
        return diff > MACRO_MIN_KCAL && diff > MACRO_MIN_RATIO * Math.max(a, b);
    }

    /** 46.0 -> "46", 46.4 -> "46.4": readable numbers in warnings. */
    static String fmt(double value) {
        double r = NutritionMath.round1(value);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}
