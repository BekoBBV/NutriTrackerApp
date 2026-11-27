package com.bekob.nutriscan.log;

import java.time.LocalTime;

/** The meals of a day, in display order. */
public enum MealType {
    BREAKFAST, LUNCH, DINNER, SNACK;

    private static final LocalTime LUNCH_FROM = LocalTime.of(11, 0);
    private static final LocalTime DINNER_FROM = LocalTime.of(16, 0);
    private static final LocalTime SNACK_FROM = LocalTime.of(22, 0);
    private static final LocalTime BREAKFAST_FROM = LocalTime.of(5, 0);

    /**
     * Default when the app doesn't say which meal: by the user's local time.
     * 05:00-10:59 breakfast, 11:00-15:59 lunch, 16:00-21:59 dinner, otherwise (night) snack.
     */
    public static MealType forTime(LocalTime t) {
        if (t.isBefore(BREAKFAST_FROM)) {
            return SNACK;
        }
        if (t.isBefore(LUNCH_FROM)) {
            return BREAKFAST;
        }
        if (t.isBefore(DINNER_FROM)) {
            return LUNCH;
        }
        if (t.isBefore(SNACK_FROM)) {
            return DINNER;
        }
        return SNACK;
    }
}
