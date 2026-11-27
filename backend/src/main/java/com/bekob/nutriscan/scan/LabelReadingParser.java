package com.bekob.nutriscan.scan;

import java.util.Optional;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the model's text answer into a {@link LabelReading}, defensively.
 *
 * <p>We ask for "JSON only", but language models sometimes add ```json fences,
 * a sentence before the JSON, or write "0,56" (comma decimal, as on Bulgarian labels).
 * This class tolerates those; anything worse returns {@code Optional.empty()} and the
 * service decides whether to retry.
 */
@Component
class LabelReadingParser {

    private final JsonMapper jsonMapper;

    LabelReadingParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    Optional<LabelReading> parse(String modelText) {
        if (modelText == null) {
            return Optional.empty();
        }
        // Keep only the outermost {...}: drops code fences and any chatter around it.
        int start = modelText.indexOf('{');
        int end = modelText.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return Optional.empty();
        }

        JsonNode json;
        try {
            json = jsonMapper.readTree(modelText.substring(start, end + 1));
        } catch (JacksonException e) {
            return Optional.empty();
        }
        if (!json.isObject()) {
            return Optional.empty();
        }

        return Optional.of(new LabelReading(
                // Missing flag = assume it is a label (older prompt versions didn't send it).
                json.path("isNutritionLabel").asBoolean(true),
                text(json, "productName"),
                text(json, "per100Unit"),
                number(json, "energyKj"),
                number(json, "energyKcal"),
                number(json, "fatG"),
                number(json, "saturatedFatG"),
                number(json, "carbsG"),
                number(json, "sugarsG"),
                number(json, "proteinG"),
                number(json, "saltG"),
                number(json, "fiberG"),
                text(json, "servingSize")));
    }

    /** null for missing / null / blank / "null" values. */
    private static String text(JsonNode json, String field) {
        JsonNode node = json.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asString("").trim();
        return value.isEmpty() || value.equalsIgnoreCase("null") ? null : value;
    }

    /**
     * Accepts a JSON number (0.56) or a string ("0,56", "0.56 g", "<0.5").
     * Returns null if there is no usable number. Negative values make no sense on a label.
     */
    static Double number(JsonNode json, String field) {
        JsonNode node = json.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            double v = node.asDouble();
            return v < 0 ? null : v;
        }
        // e.g. "0,56 g" -> "0.56"; "<0.5" -> "0.5" (labels print "<0,5 g" for traces)
        String cleaned = node.asString("").replace(',', '.').replaceAll("[^0-9.]", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
