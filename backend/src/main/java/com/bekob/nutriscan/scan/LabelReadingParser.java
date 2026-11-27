package com.bekob.nutriscan.scan;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
                // Energy fields pass a unit hint: a string like "74 kJ / 17.6 kcal" holds both.
                number(json, "energyKj", KJ_VALUE),
                number(json, "energyKcal", KCAL_VALUE),
                number(json, "fatG", null),
                number(json, "saturatedFatG", null),
                number(json, "carbsG", null),
                number(json, "sugarsG", null),
                number(json, "proteinG", null),
                number(json, "saltG", null),
                number(json, "fiberG", null),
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
     * One number as written on labels: "17", "0,56", "0.56", or with a space as thousands
     * separator ("1 046", common in Bulgaria). Group 1 = whole part, group 2 = decimals.
     */
    private static final String NUMBER = "(\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d+)(?:[.,](\\d+))?";
    private static final Pattern FIRST_NUMBER = Pattern.compile(NUMBER);
    /** A number directly followed by its unit, e.g. "74 kJ" / "17,6 kcal" / "17.6 ккал". */
    static final Pattern KJ_VALUE = Pattern.compile(NUMBER + "\\s*(?:kj|кдж)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static final Pattern KCAL_VALUE = Pattern.compile(NUMBER + "\\s*(?:kcal|ккал)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * Accepts a JSON number (0.56) or a string ("0,56", "0.56 g", "<0.5", "1 046 kJ").
     * From a string we take ONE number, never glue digits together: "74 kJ / 17.6 kcal" must
     * not become 7417.6. If {@code unitHint} is given (energy fields), the number next to that
     * unit wins; otherwise the first number. Returns null if there is no usable number.
     * Negative values make no sense on a label.
     */
    static Double number(JsonNode json, String field, Pattern unitHint) {
        JsonNode node = json.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            double v = node.asDouble();
            return v < 0 ? null : v;
        }

        String s = node.asString("");
        Matcher m = unitHint != null ? unitHint.matcher(s) : null;
        if (m == null || !m.find()) {
            m = FIRST_NUMBER.matcher(s);
            if (!m.find()) {
                return null;
            }
        }
        // "-3" is not a valid label value ("<0,5" for traces is fine: we keep 0.5).
        if (m.start() > 0 && s.charAt(m.start() - 1) == '-') {
            return null;
        }
        String whole = m.group(1).replaceAll("[ \\u00A0]", "");
        String decimals = m.group(2);
        return Double.parseDouble(decimals == null ? whole : whole + "." + decimals);
    }
}
