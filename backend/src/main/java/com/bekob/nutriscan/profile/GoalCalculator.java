package com.bekob.nutriscan.profile;

import java.util.List;
import java.util.Locale;

/**
 * Calculates a daily kcal goal from body data, and explains it (Phase 7c). Plain Java math,
 * no AI, no database: easy to test and to explain at the defense.
 *
 * <ol>
 *   <li><b>BMR</b> (energy at complete rest), Mifflin-St Jeor equation (1990), the one dietitians use
 *       most today: 10 × kg + 6.25 × cm − 5 × age, then +5 for men or −161 for women.</li>
 *   <li><b>× activity factor</b> (1.2 to 1.9) = total daily energy use (TDEE).</li>
 *   <li><b>Goal</b>: lose −500 kcal a day (about 0.5 kg fat a week: 7,700 kcal per kg / 7 days ≈ 1,100,
 *       so −500 is moderate), gain +300 (slow, mostly lean gain), maintain ±0.</li>
 *   <li><b>Safety</b>: a "lose" goal never goes below the BMR; everything stays within the database
 *       limits (800-6000). Rounded to 10 kcal: more precision would be false precision.</li>
 * </ol>
 * Water: 33 ml per kg body weight (a common guideline: 30-35 ml/kg), rounded to 250 ml (one glass),
 * kept between 1,500 and 4,000 ml.
 */
public final class GoalCalculator {

    public enum Sex { MALE, FEMALE }

    public enum GoalType {
        LOSE(-500, "to lose about 0.5 kg a week"),
        MAINTAIN(0, "to keep your weight"),
        GAIN(300, "to gain weight slowly");

        final int adjustment;
        final String reason;

        GoalType(int adjustment, String reason) {
            this.adjustment = adjustment;
            this.reason = reason;
        }
    }

    public enum ActivityLevel {
        SEDENTARY(1.2, "little or no exercise"),
        LIGHT(1.375, "light exercise 1-3 days a week"),
        MODERATE(1.55, "moderate exercise 3-5 days a week"),
        ACTIVE(1.725, "hard exercise 6-7 days a week"),
        VERY_ACTIVE(1.9, "very hard exercise or a physical job");

        final double factor;
        final String description;

        ActivityLevel(double factor, String description) {
            this.factor = factor;
            this.description = description;
        }
    }

    static final int MIN_GOAL = 800;  // user_profile CHECK (V1)
    static final int MAX_GOAL = 6000;
    static final int ML_PER_KG = 33;
    static final int MIN_WATER = 1500;
    static final int MAX_WATER = 4000;

    /**
     * @param steps the calculation in words, one line per step, for the app to show
     */
    public record Result(int bmr, int tdee, int suggestedKcal, int suggestedWaterMl, List<String> steps) {
    }

    private GoalCalculator() {
    }

    public static Result calculate(Sex sex, int age, int heightCm, double weightKg, ActivityLevel activity, GoalType goal) {
        double bmr = 10 * weightKg + 6.25 * heightCm - 5 * age + (sex == Sex.MALE ? 5 : -161);
        double tdee = bmr * activity.factor;

        int kcal = roundTo(tdee + goal.adjustment, 10);
        String note = "";
        if (goal == GoalType.LOSE && kcal < bmr) {
            kcal = roundTo(bmr, 10);
            note = " (kept at your BMR, never below it)";
        }
        if (kcal < MIN_GOAL || kcal > MAX_GOAL) {
            kcal = Math.max(MIN_GOAL, Math.min(MAX_GOAL, kcal));
            note = " (kept within " + MIN_GOAL + "-" + MAX_GOAL + " kcal)";
        }

        int water = Math.max(MIN_WATER, Math.min(MAX_WATER, roundTo(weightKg * ML_PER_KG, 250)));

        String bmrLine = "Resting energy (BMR): 10 × " + num(weightKg) + " kg + 6.25 × " + heightCm + " cm − 5 × " + age
                + (sex == Sex.MALE ? " + 5" : " − 161") + " = " + kcalText(bmr);
        String tdeeLine = "× " + num(activity.factor) + " for " + activity.description + " = " + kcalText(tdee) + " a day";
        String goalLine = goal.adjustment == 0
                ? "Goal " + goal.reason + ": " + kcalText(kcal) + note
                : (goal.adjustment > 0 ? "+ " : "− ") + Math.abs(goal.adjustment) + " kcal " + goal.reason + " = " + kcalText(kcal)
                        + note;
        String waterLine = "Water: 33 ml × " + num(weightKg) + " kg ≈ " + String.format(Locale.US, "%,d", water) + " ml";

        return new Result((int) Math.round(bmr), (int) Math.round(tdee), kcal, water,
                List.of(bmrLine, tdeeLine, goalLine, waterLine));
    }

    private static int roundTo(double value, int step) {
        return (int) (Math.round(value / step) * step);
    }

    private static String kcalText(double kcal) {
        // Locale.US: "1,755" everywhere (a Bulgarian default locale would print "1 755").
        return String.format(Locale.US, "%,d kcal", Math.round(kcal));
    }

    /** 75.0 -> "75", 72.5 -> "72.5", 1.375 -> "1.375". */
    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
