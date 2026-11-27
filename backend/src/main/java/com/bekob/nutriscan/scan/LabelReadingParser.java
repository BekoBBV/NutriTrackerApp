package com.bekob.nutriscan.scan;

import static com.bekob.nutriscan.scan.ModelJson.KCAL_VALUE;
import static com.bekob.nutriscan.scan.ModelJson.KJ_VALUE;
import static com.bekob.nutriscan.scan.ModelJson.number;
import static com.bekob.nutriscan.scan.ModelJson.text;

import java.util.Optional;

import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the vision model's text answer for a LABEL into a {@link LabelReading}, defensively
 * (see {@link ModelJson}). Unusable text returns {@code Optional.empty()} and the caller
 * decides whether to retry.
 */
@Component
class LabelReadingParser {

    private final JsonMapper jsonMapper;

    LabelReadingParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    Optional<LabelReading> parse(String modelText) {
        return ModelJson.extractObject(jsonMapper, modelText).map(json -> new LabelReading(
                // Missing flag = assume it is a label (older prompt versions didn't send it).
                json.path("isNutritionLabel").asBoolean(true),
                text(json, "productName"),
                text(json, "per100Unit"),
                // Energy fields pass a unit hint: a string like "74 kJ / 17.6 kcal" holds both.
                number(json, "energyKj", KJ_VALUE),
                number(json, "energyKcal", KCAL_VALUE),
                number(json, "fatG"),
                number(json, "saturatedFatG"),
                number(json, "carbsG"),
                number(json, "sugarsG"),
                number(json, "proteinG"),
                number(json, "saltG"),
                number(json, "fiberG"),
                text(json, "servingSize")));
    }
}
