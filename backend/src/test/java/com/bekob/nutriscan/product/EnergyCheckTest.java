package com.bekob.nutriscan.product;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EnergyCheckTest {

    @Test
    void consistentValuesGiveNoWarning() {
        // Oats: 370 kcal, 1550 kJ (= 370.5), macros 4*13 + 4*59 + 9*7 = 351.
        EnergyCheck.Result r = EnergyCheck.check(370.0, 1550.0, 13.0, 59.0, 7.0, "g");

        assertThat(r.kcal()).isEqualTo(370.0);
        assertThat(r.suggestedKcal()).isNull();
        assertThat(r.warnings()).isEmpty();
    }

    @Test
    void suggestsAFixOnlyWhenKjAndMacrosAgree() {
        EnergyCheck.Result redBull = EnergyCheck.check(463.0, 194.0, 0.0, 11.0, 0.0, "ml");
        assertThat(redBull.suggestedKcal()).isEqualTo(46.4);

        // kJ disagrees, but no macros to break the tie: warn, don't guess.
        EnergyCheck.Result noMacros = EnergyCheck.check(463.0, 194.0, null, 11.0, null, "ml");
        assertThat(noMacros.suggestedKcal()).isNull();
        assertThat(noMacros.warnings()).singleElement().asString().contains("don't match");
    }

    @Test
    void kcalFarFromMacrosIsAWarningOnly() {
        EnergyCheck.Result r = EnergyCheck.check(500.0, null, 0.0, 11.0, 0.0, "ml");

        assertThat(r.kcal()).isEqualTo(500.0);
        assertThat(r.suggestedKcal()).isNull();
        assertThat(r.warnings()).singleElement().asString().contains("inconsistent");
    }

    @Test
    void missingEnergyAsksTheUser() {
        EnergyCheck.Result r = EnergyCheck.check(null, null, 1.0, 2.0, 3.0, "g");

        assertThat(r.kcal()).isNull();
        assertThat(r.warnings()).singleElement().asString().contains("Enter the kcal");
    }

    @Test
    void numbersInWarningsAreReadable() {
        assertThat(EnergyCheck.fmt(46.0)).isEqualTo("46");
        assertThat(EnergyCheck.fmt(46.36)).isEqualTo("46.4");
    }
}
