package com.bekob.nutriscan.profile;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.profile.GoalCalculator.ActivityLevel;
import com.bekob.nutriscan.profile.GoalCalculator.GoalType;
import com.bekob.nutriscan.profile.GoalCalculator.Result;
import com.bekob.nutriscan.profile.GoalCalculator.Sex;

/** Expected numbers worked out by hand from the Mifflin-St Jeor formula. */
class GoalCalculatorTest {

    @Test
    void manModeratelyActiveWantingToLose() {
        // BMR = 10*75 + 6.25*180 - 5*25 + 5 = 750 + 1125 - 125 + 5 = 1755
        // TDEE = 1755 * 1.55 = 2720.25; goal = 2720.25 - 500 = 2220.25 -> 2220
        Result r = GoalCalculator.calculate(Sex.MALE, 25, 180, 75, ActivityLevel.MODERATE, GoalType.LOSE);

        assertThat(r.bmr()).isEqualTo(1755);
        assertThat(r.tdee()).isEqualTo(2720);
        assertThat(r.suggestedKcal()).isEqualTo(2220);
        assertThat(r.suggestedWaterMl()).isEqualTo(2500); // 75 * 33 = 2475 -> 2500
        assertThat(r.steps()).hasSize(4);
        assertThat(r.steps().get(0)).isEqualTo("Resting energy (BMR): 10 × 75 kg + 6.25 × 180 cm − 5 × 25 + 5 = 1,755 kcal");
        assertThat(r.steps().get(1)).isEqualTo("× 1.55 for moderate exercise 3-5 days a week = 2,720 kcal a day");
        assertThat(r.steps().get(2)).isEqualTo("− 500 kcal to lose about 0.5 kg a week = 2,220 kcal");
    }

    @Test
    void womanSedentaryMaintaining() {
        // BMR = 10*60 + 6.25*165 - 5*30 - 161 = 600 + 1031.25 - 150 - 161 = 1320.25
        // TDEE = 1320.25 * 1.2 = 1584.3 -> 1580
        Result r = GoalCalculator.calculate(Sex.FEMALE, 30, 165, 60, ActivityLevel.SEDENTARY, GoalType.MAINTAIN);

        assertThat(r.bmr()).isEqualTo(1320);
        assertThat(r.suggestedKcal()).isEqualTo(1580);
        assertThat(r.steps().get(2)).isEqualTo("Goal to keep your weight: 1,580 kcal");
        assertThat(r.suggestedWaterMl()).isEqualTo(2000); // 1980 -> 2000
    }

    @Test
    void gainAddsThreeHundred() {
        Result r = GoalCalculator.calculate(Sex.MALE, 25, 180, 75, ActivityLevel.MODERATE, GoalType.GAIN);
        assertThat(r.suggestedKcal()).isEqualTo(3020); // 2720.25 + 300 -> 3020
    }

    @Test
    void losingNeverGoesBelowTheBmr() {
        // Small, inactive person: BMR = 10*45 + 6.25*150 - 5*70 - 161 = 450 + 937.5 - 350 - 161 = 876.5
        // TDEE = 1051.8; minus 500 = 551.8 < BMR -> held at the BMR (880).
        Result r = GoalCalculator.calculate(Sex.FEMALE, 70, 150, 45, ActivityLevel.SEDENTARY, GoalType.LOSE);

        assertThat(r.suggestedKcal()).isEqualTo(880);
        assertThat(r.steps().get(2)).contains("never below it");
    }

    @Test
    void staysInsideTheDatabaseLimitsAndSaneWater() {
        Result huge = GoalCalculator.calculate(Sex.MALE, 18, 230, 300, ActivityLevel.VERY_ACTIVE, GoalType.GAIN);
        assertThat(huge.suggestedKcal()).isEqualTo(6000);
        assertThat(huge.suggestedWaterMl()).isEqualTo(4000);

        Result light = GoalCalculator.calculate(Sex.FEMALE, 90, 120, 35, ActivityLevel.SEDENTARY, GoalType.LOSE);
        assertThat(light.suggestedKcal()).isGreaterThanOrEqualTo(800);
        assertThat(light.suggestedWaterMl()).isEqualTo(1500);
    }
}
