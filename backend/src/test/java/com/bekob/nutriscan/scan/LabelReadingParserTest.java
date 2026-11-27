package com.bekob.nutriscan.scan;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class LabelReadingParserTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final LabelReadingParser parser = new LabelReadingParser(jsonMapper);

    @Test
    void parsesTheRealGemmaAnswerForTheBulgarianLabel() throws Exception {
        String content;
        try (InputStream in = getClass().getResourceAsStream("/cloudflare/gemma-label-banana-juice.json")) {
            content = jsonMapper.readTree(in).path("choices").path(0).path("message").path("content").asString();
        }

        LabelReading r = parser.parse(content).orElseThrow();

        // Ground truth from the photo (per 100 ml): 74 kJ / 17.6 kcal, fat 0, sat 0,
        // carbs 10, sugars 4.3, protein 0.56, salt 0.
        assertThat(r.nutritionLabel()).isTrue();
        assertThat(r.per100Unit()).isEqualTo("ml");
        assertThat(r.energyKj()).isEqualTo(74.0);
        assertThat(r.energyKcal()).isEqualTo(17.6);
        assertThat(r.fatG()).isEqualTo(0.0);
        assertThat(r.saturatedFatG()).isEqualTo(0.0);
        assertThat(r.carbsG()).isEqualTo(10.0);
        assertThat(r.sugarsG()).isEqualTo(4.3);
        assertThat(r.proteinG()).isEqualTo(0.56);
        assertThat(r.saltG()).isEqualTo(0.0);
        assertThat(r.fiberG()).isNull();
        assertThat(r.productName()).isNull();
    }

    @Test
    void toleratesMarkdownFencesAndChatter() {
        String answer = """
                Sure! Here is the data:
                ```json
                {"isNutritionLabel": true, "per100Unit": "g", "energyKcal": 250}
                ```
                """;

        assertThat(parser.parse(answer)).hasValueSatisfying(r -> assertThat(r.energyKcal()).isEqualTo(250.0));
    }

    @Test
    void acceptsCommaDecimalsAndUnitsInStrings() {
        LabelReading r = parser.parse("""
                {"proteinG": "0,56 g", "saltG": "<0,01", "fatG": "null", "carbsG": -3}""").orElseThrow();

        assertThat(r.proteinG()).isEqualTo(0.56);
        assertThat(r.saltG()).isEqualTo(0.01);
        assertThat(r.fatG()).isNull();
        assertThat(r.carbsG()).as("negative values are impossible on a label").isNull();
    }

    @Test
    void readsTheNotALabelAnswer() {
        assertThat(parser.parse("{\"isNutritionLabel\": false}"))
                .hasValueSatisfying(r -> assertThat(r.nutritionLabel()).isFalse());
    }

    @Test
    void returnsEmptyForGarbage() {
        assertThat(parser.parse(null)).isEmpty();
        assertThat(parser.parse("")).isEmpty();
        assertThat(parser.parse("I cannot read this image.")).isEmpty();
        assertThat(parser.parse("{\"energyKcal\": 12, \"fatG\": ")).isEmpty(); // cut off mid-JSON
        assertThat(parser.parse("[1, 2, 3]")).isEmpty();
    }
}
