package com.bekob.nutriscan.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the vision model's answer for a MEAL photo into a {@link MealReading}.
 * Expected: {@code {"isFood": true, "items": [{"name": "white rice", "estimatedGrams": 200}]}}.
 */
@Component
class MealReadingParser {

    /** More than this on one plate is almost certainly the model listing garnish or noise. */
    static final int MAX_ITEMS = 10;
    /**
     * One food on one plate weighing more than this is a misread, not an estimate (same limit as
     * typed descriptions). It becomes "no estimate", so the user is asked to enter the grams.
     */
    static final int MAX_GRAMS = 2000;

    private final JsonMapper jsonMapper;

    MealReadingParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    Optional<MealReading> parse(String modelText) {
        Optional<JsonNode> parsed = ModelJson.extractObject(jsonMapper, modelText);
        if (parsed.isEmpty()) {
            return Optional.empty();
        }
        JsonNode json = parsed.get();
        boolean isFood = json.path("isFood").asBoolean(true);

        JsonNode itemsNode = json.path("items");
        if (isFood && !itemsNode.isArray()) {
            return Optional.empty(); // claims food but no list: unusable, let the caller retry
        }

        List<MealReading.Item> items = new ArrayList<>();
        for (JsonNode item : itemsNode) {
            String name = ModelJson.text(item, "name");
            if (name == null) {
                continue; // an item without a name is useless
            }
            Double grams = ModelJson.number(item, "estimatedGrams");
            // Round: "about 183.4 g" is false precision for an estimate. 0 g means "no estimate".
            Integer rounded = grams == null || grams < 1 || grams > MAX_GRAMS ? null : (int) Math.round(grams);
            items.add(new MealReading.Item(name, rounded));
            if (items.size() == MAX_ITEMS) {
                break;
            }
        }
        return Optional.of(new MealReading(isFood, List.copyOf(items)));
    }
}
