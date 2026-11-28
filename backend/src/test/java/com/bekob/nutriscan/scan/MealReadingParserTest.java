package com.bekob.nutriscan.scan;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class MealReadingParserTest {

    private final MealReadingParser parser = new MealReadingParser(JsonMapper.builder().build());

    @Test
    void roundsEstimatesAndTreatsZeroOrAbsurdGramsAsNoEstimate() {
        MealReading reading = parser.parse("""
                {"isFood": true, "items": [
                  {"name": "rice", "estimatedGrams": "about 183.4 g"},
                  {"name": "salt", "estimatedGrams": 0},
                  {"name": "steak", "estimatedGrams": 12000}]}""").orElseThrow();

        // 12 kg of steak on one plate is a misread (code review): the user is asked for the grams instead.
        assertThat(reading.items()).extracting(MealReading.Item::estimatedGrams).containsExactly(183, null, null);
    }

    @Test
    void stopsAtTenItems() {
        StringBuilder many = new StringBuilder("{\"isFood\": true, \"items\": [");
        for (int i = 0; i < 15; i++) {
            many.append(i == 0 ? "" : ",").append("{\"name\": \"food ").append(i).append("\", \"estimatedGrams\": 50}");
        }
        assertThat(parser.parse(many.append("]}").toString()).orElseThrow().items()).hasSize(MealReadingParser.MAX_ITEMS);
    }
}
