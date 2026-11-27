package com.bekob.nutriscan.log;

/**
 * How a food entry was created. Stored as text (e.g. "MEAL_PHOTO"); the database only
 * accepts these five values (CHECK constraint in V1).
 */
public enum Source {
    LABEL(true),
    MEAL_PHOTO(false),
    VOICE(false),
    BARCODE(true),
    MANUAL(true);

    private final boolean verified;

    Source(boolean verified) {
        this.verified = verified;
    }

    /**
     * Verified = the AMOUNT is real, not guessed by AI. Label, barcode and manual entries use
     * values from the label/USDA AND an amount the user set. Meal photo and voice also use USDA
     * values, but their grams were estimated by AI, so their kcal count as "estimated".
     * (Berk's decision, Phase 3.)
     */
    public boolean verified() {
        return verified;
    }
}
