package com.bekob.nutriscan.nutrition;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NutritionMathTest {

    @Test
    void convertsKilojoulesToKilocalories() {
        // From the real banana-juice label: 74 kJ printed next to 17.6 kcal.
        assertThat(NutritionMath.kjToKcal(74)).isEqualTo(17.7);
        // 4184 kJ is exactly 1000 kcal by definition.
        assertThat(NutritionMath.kjToKcal(4184)).isEqualTo(1000.0);
        assertThat(NutritionMath.kjToKcal(0)).isEqualTo(0.0);
    }

    @Test
    void estimatesKcalFromMacrosWithAtwaterFactors() {
        // 10 g carbs * 4 + 0.56 g protein * 4 + 0 g fat * 9 = 42.24 -> 42.2
        assertThat(NutritionMath.estimateKcalFromMacros(10, 0.56, 0)).isEqualTo(42.2);
        // fat counts 9 per gram
        assertThat(NutritionMath.estimateKcalFromMacros(0, 0, 10)).isEqualTo(90.0);
    }

    @Test
    void scalesPer100GramValuesToTheAmountEaten() {
        assertThat(NutritionMath.scale(130.0, 200)).isEqualTo(260.0);   // cooked rice
        assertThat(NutritionMath.scale(2.39, 80)).isEqualTo(1.9);       // 1.912 -> 1.9
        assertThat(NutritionMath.scale(90.0, 0.5)).isEqualTo(0.5);      // 0.45 -> 0.5
        assertThat(NutritionMath.scale(null, 100)).as("unknown stays unknown, not 0").isNull();
    }

    @Test
    void roundsToOneDecimal() {
        assertThat(NutritionMath.round1(17.6864)).isEqualTo(17.7);
        assertThat(NutritionMath.round1(17.64)).isEqualTo(17.6);
    }
}
