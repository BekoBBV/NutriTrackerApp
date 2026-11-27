package com.bekob.nutriscan.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayDeque;
import java.util.Deque;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;

import tools.jackson.databind.json.JsonMapper;

/**
 * The scan logic without any network: a fake {@link VisionProvider} returns scripted answers.
 * (This is what the VisionProvider interface buys us in tests.)
 */
class LabelScanServiceTest {

    private static final String MODEL = "@cf/google/gemma-4-26b-a4b-it";
    private static final byte[] IMAGE = {1, 2, 3};

    /** Real answer for the banana-juice label (see test resources). */
    private static final String BANANA_JUICE = """
            {"productName": null, "per100Unit": "ml", "energyKj": 74, "energyKcal": 17.6, "fatG": 0,
             "saturatedFatG": 0, "carbsG": 10, "sugarsG": 4.3, "proteinG": 0.56, "saltG": 0, "fiberG": null,
             "servingSize": "250 ml"}""";

    /** Plays back answers in order and counts calls (to prove we retry at most once). */
    static class FakeVision implements VisionProvider {
        final Deque<VisionResult> answers = new ArrayDeque<>();
        int calls;

        FakeVision answer(String text, String finishReason) {
            answers.add(new VisionResult(text, MODEL, finishReason));
            return this;
        }

        @Override
        public VisionResult analyze(byte[] image, String mimeType, String prompt) {
            calls++;
            return answers.removeFirst();
        }
    }

    private LabelScanService service(FakeVision vision) {
        return new LabelScanService(vision, new LabelReadingParser(JsonMapper.builder().build()));
    }

    @Test
    void returnsPrintedValuesAndTheModelId() {
        FakeVision vision = new FakeVision().answer(BANANA_JUICE, "stop");

        LabelScanDto dto = service(vision).scanLabel(IMAGE, "image/jpeg");

        assertThat(dto.model()).isEqualTo(MODEL);
        assertThat(dto.per100Unit()).isEqualTo("ml");
        assertThat(dto.energyKcal()).isEqualTo(17.6);   // printed value kept, not "corrected"
        assertThat(dto.carbsG()).isEqualTo(10.0);
        assertThat(dto.proteinG()).isEqualTo(0.56);
        assertThat(dto.servingSize()).isEqualTo("250 ml");
        assertThat(vision.calls).isEqualTo(1);
    }

    @Test
    void warnsWhenLabelIsInconsistentWithItsOwnMacros() {
        // Real case: 10 g carbs + 0.56 g protein ~ 42 kcal, but the label prints 17.6 kcal.
        LabelScanDto dto = service(new FakeVision().answer(BANANA_JUICE, "stop")).scanLabel(IMAGE, "image/jpeg");

        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("Label values look inconsistent"));
        // kJ and kcal agree with each other (74 / 4.184 = 17.7), so no kJ warning.
        assertThat(dto.warnings()).noneMatch(w -> w.startsWith("kJ and kcal"));
    }

    @Test
    void convertsKjToKcalInJavaWhenOnlyKjIsPrinted() {
        String kjOnly = """
                {"per100Unit": "g", "energyKj": 1046, "energyKcal": null, "carbsG": 60, "proteinG": 0, "fatG": 0,
                 "servingSize": "30 g"}""";

        LabelScanDto dto = service(new FakeVision().answer(kjOnly, "stop")).scanLabel(IMAGE, "image/jpeg");

        assertThat(dto.energyKcal()).isEqualTo(250.0); // 1046 / 4.184 = 250.0
        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("Only kJ printed"));
    }

    @Test
    void retriesOnceOnInvalidJsonThenSucceeds() {
        FakeVision vision = new FakeVision()
                .answer("Sorry, I can't comply.", "stop")
                .answer(BANANA_JUICE, "stop");

        LabelScanDto dto = service(vision).scanLabel(IMAGE, "image/jpeg");

        assertThat(dto.energyKcal()).isEqualTo(17.6);
        assertThat(vision.calls).isEqualTo(2);
    }

    @Test
    void givesUpAfterTwoBadAnswersAndNeverLoops() {
        FakeVision vision = new FakeVision()
                .answer("I can't read that.", "stop")
                .answer("not json at all", "stop")
                .answer(BANANA_JUICE, "stop");     // must never be reached

        assertThatThrownBy(() -> service(vision).scanLabel(IMAGE, "image/jpeg"))
                .isInstanceOf(ExternalApiException.class);
        assertThat(vision.calls).isEqualTo(VisionJsonReader.MAX_ATTEMPTS).isEqualTo(2);
    }

    @Test
    void cutOffAnswerFailsWithoutRetrying() {
        // Same request at temperature 0 would be cut off again: a retry only wastes quota.
        FakeVision vision = new FakeVision()
                .answer("{\"energyKcal\": 1", "length")
                .answer(BANANA_JUICE, "stop");     // must never be reached

        assertThatThrownBy(() -> service(vision).scanLabel(IMAGE, "image/jpeg"))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("cut off");
        assertThat(vision.calls).isEqualTo(1);
    }

    @Test
    void labelWithNoReadableValuesIsBadInput() {
        // e.g. a blurry photo: the model sees a table but can't read any number.
        FakeVision vision = new FakeVision().answer("""
                {"isNutritionLabel": true, "per100Unit": "g", "energyKcal": null, "fatG": null}""", "stop");

        assertThatThrownBy(() -> service(vision).scanLabel(IMAGE, "image/jpeg"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("Couldn't read any values");
        assertThat(vision.calls).isEqualTo(1);
    }

    @Test
    void normalizesUnitsTheModelWritesInDifferentWays() {
        assertThat(LabelScanService.normalizeUnit("ml")).isEqualTo("ml");
        assertThat(LabelScanService.normalizeUnit("100 ml")).isEqualTo("ml");
        assertThat(LabelScanService.normalizeUnit("per 100 mL")).isEqualTo("ml");
        assertThat(LabelScanService.normalizeUnit("100 мл")).isEqualTo("ml");
        assertThat(LabelScanService.normalizeUnit("100g")).isEqualTo("g");
        assertThat(LabelScanService.normalizeUnit("на 100 грама")).isEqualTo("g");
        assertThat(LabelScanService.normalizeUnit("kg")).isNull();
        assertThat(LabelScanService.normalizeUnit(null)).isNull();
    }

    @Test
    void photoWithoutALabelIsBadInput() {
        FakeVision vision = new FakeVision().answer("{\"isNutritionLabel\": false}", "stop");

        assertThatThrownBy(() -> service(vision).scanLabel(IMAGE, "image/jpeg"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("No nutrition label");
        assertThat(vision.calls).as("a clear 'no label' answer is not retried").isEqualTo(1);
    }

    @Test
    void warnsAboutMissingServingSizeAndUnknownUnit() {
        String noExtras = "{\"energyKcal\": 100, \"per100Unit\": null, \"servingSize\": null}";

        LabelScanDto dto = service(new FakeVision().answer(noExtras, "stop")).scanLabel(IMAGE, "image/jpeg");

        assertThat(dto.per100Unit()).isEqualTo("g");
        assertThat(dto.warnings())
                .anyMatch(w -> w.startsWith("Couldn't tell if values are per 100 g"))
                .anyMatch(w -> w.equals("No serving size found on the label."));
    }
}
