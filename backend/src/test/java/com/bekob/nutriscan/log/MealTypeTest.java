package com.bekob.nutriscan.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

class MealTypeTest {

    @Test
    void defaultMealFollowsTheClockIncludingTheBoundaries() {
        assertThat(MealType.forTime(LocalTime.of(4, 59))).isEqualTo(MealType.SNACK);
        assertThat(MealType.forTime(LocalTime.of(5, 0))).isEqualTo(MealType.BREAKFAST);
        assertThat(MealType.forTime(LocalTime.of(10, 59))).isEqualTo(MealType.BREAKFAST);
        assertThat(MealType.forTime(LocalTime.of(11, 0))).isEqualTo(MealType.LUNCH);
        assertThat(MealType.forTime(LocalTime.of(15, 59))).isEqualTo(MealType.LUNCH);
        assertThat(MealType.forTime(LocalTime.of(16, 0))).isEqualTo(MealType.DINNER);
        assertThat(MealType.forTime(LocalTime.of(21, 59))).isEqualTo(MealType.DINNER);
        assertThat(MealType.forTime(LocalTime.of(22, 0))).isEqualTo(MealType.SNACK);
        assertThat(MealType.forTime(LocalTime.MIDNIGHT)).isEqualTo(MealType.SNACK);
    }

    @Test
    void onlyEntriesWithARealAmountCountAsVerified() {
        assertThat(Source.LABEL.verified()).isTrue();
        assertThat(Source.BARCODE.verified()).isTrue();
        assertThat(Source.MANUAL.verified()).isTrue();
        assertThat(Source.MEAL_PHOTO.verified()).as("grams estimated by AI").isFalse();
        assertThat(Source.VOICE.verified()).as("grams estimated by AI").isFalse();
    }
}
