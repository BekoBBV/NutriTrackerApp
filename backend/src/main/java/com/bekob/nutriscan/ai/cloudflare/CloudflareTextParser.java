package com.bekob.nutriscan.ai.cloudflare;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.config.CloudflareProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Text LLM via Cloudflare Workers AI (model from {@code nutriscan.cloudflare.models.text},
 * currently Mistral Small 3.1).
 *
 * <p>Uses {@code guided_json}: we send a JSON schema and Cloudflare forces the model's answer
 * to match it, so we don't depend on the model "behaving". Format checked live on 2026-11-27.
 */
@Component
public class CloudflareTextParser implements TextParser {

    static final String NORMALIZE_PROMPT = """
            You turn food names into short search terms for the USDA FoodData Central database.
            Use the USDA style: main food first, then the preparation, e.g. "chicken breast grilled",
            "rice white cooked", "zucchini cooked", "spinach creamed", "egg boiled".
            For the preparation use only one of these USDA words: raw, cooked, boiled, steamed, grilled,
            roasted, baked, fried, stewed, creamed, mashed, toasted. Map others to the closest one
            (pan-seared -> fried, sauteed -> fried, poached -> boiled).
            For vegetables use "cooked" unless they are raw, boiled, steamed, fried, creamed or mashed
            (USDA has almost no "roasted" vegetables: "zucchini roasted" only finds zucchini bread).
            Drop sauces, brands, adjectives like "delicious" and amounts. Never add amounts or calories.
            Keep the same order and give exactly one search term per input name.""";

    static final String PICK_PROMPT = """
            You match foods to entries of the USDA FoodData Central database.
            For each item you get the food (as seen on a plate) and numbered USDA options.
            Choose the option that best matches a typical, plain version of that food:
            - the same food and preparation (a chicken BREAST is not ground chicken or liver);
            - prefer plain defaults ("no added fat", "without sauce", "skin not eaten", "NS", "NFS")
              unless the food mentions the sauce, fat or skin;
            - avoid baby food, "as ingredient" and unusual varieties (e.g. glutinous rice) unless named.
            If the exact preparation is not among the options, choose the same food with the closest
            preparation (roasted zucchini -> cooked/boiled zucchini). Answer -1 only if no option is the same food.
            Give exactly one option number per item, in item order. Never write a name.""";

    /**
     * The answer must be {"picks": [3, -1, 0]}: one option number per item, in order.
     * A plain number list on purpose: with a list of {"item", "choice"} objects, Mistral's
     * guided decoding got stuck writing spaces until max_tokens (seen live on 2026-11-27).
     */
    static final Map<String, Object> PICK_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of("picks", Map.of(
                    "type", "array",
                    "items", Map.of("type", "integer"))),
            "required", List.of("picks"));

    /** The answer must be {"items": [{"input": "...", "searchTerm": "..."}, ...]}. */
    static final Map<String, Object> NORMALIZE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of("items", Map.of(
                    "type", "array",
                    "items", Map.of(
                            "type", "object",
                            "properties", Map.of(
                                    "input", Map.of("type", "string"),
                                    "searchTerm", Map.of("type", "string")),
                            "required", List.of("input", "searchTerm")))),
            "required", List.of("items"));

    private final CloudflareClient client;
    private final JsonMapper jsonMapper;
    private final String model;

    public CloudflareTextParser(CloudflareClient client, CloudflareProperties props, JsonMapper jsonMapper) {
        this.client = client;
        this.jsonMapper = jsonMapper;
        this.model = props.models().text();
    }

    @Override
    public SearchTermsResult toUsdaSearchTerms(List<String> foodNames) {
        Map<String, Object> body = Map.of(
                "messages", List.of(
                        Map.of("role", "system", "content", NORMALIZE_PROMPT),
                        // The names as a JSON array: unambiguous even if a name contains a comma.
                        Map.of("role", "user", "content", jsonMapper.writeValueAsString(foodNames))),
                "guided_json", NORMALIZE_SCHEMA,
                "max_tokens", 60 + 40 * foodNames.size(),
                "temperature", 0);

        JsonNode answer = answerJson(client.run(model, body));
        return new SearchTermsResult(matchToInputs(foodNames, answer), model);
    }

    @Override
    public PickResult pickBestOptions(List<PickQuestion> questions) {
        // Numbered, so the model answers with numbers only and can't invent an entry.
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            PickQuestion q = questions.get(i);
            List<String> numbered = new ArrayList<>();
            for (int o = 0; o < q.options().size(); o++) {
                numbered.add(o + ": " + q.options().get(o));
            }
            items.add(Map.of("item", i, "food", q.food(), "options", numbered));
        }
        Map<String, Object> body = Map.of(
                "messages", List.of(
                        Map.of("role", "system", "content", PICK_PROMPT),
                        Map.of("role", "user", "content", jsonMapper.writeValueAsString(items))),
                "guided_json", PICK_SCHEMA,
                "max_tokens", 30 + 10 * questions.size(),
                "temperature", 0);

        JsonNode answer = answerJson(client.run(model, body));
        return new PickResult(picksFor(questions, answer), model);
    }

    /**
     * One pick per question, from {"picks": [3, -1, 0]} (position = item). An index outside
     * the options (the model "making something up"), a non-number, or a missing answer
     * becomes -1, the same as the model saying "none fits".
     */
    static List<Integer> picksFor(List<PickQuestion> questions, JsonNode answer) {
        JsonNode raw = answer.path("picks");
        List<Integer> picks = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            JsonNode p = raw.path(i);
            int choice = p.isIntegralNumber() ? p.asInt() : -1;
            boolean valid = choice >= 0 && choice < questions.get(i).options().size();
            picks.add(valid ? choice : -1);
        }
        return picks;
    }

    /**
     * Mistral returns the answer twice: {@code result.response} (already a JSON object when
     * guided_json is used) and {@code result.choices[0].message.content} (as a string).
     * Package-private and static for a unit test with a saved real response.
     */
    static JsonNode answerJson(JsonNode result, JsonMapper jsonMapper) {
        // Cut off at max_tokens: the JSON is incomplete. Say so clearly (not "invalid JSON").
        if ("length".equals(result.path("choices").path(0).path("finish_reason").asString(""))) {
            throw new ExternalApiException("The text model's answer was cut off.");
        }
        JsonNode response = result.path("response");
        if (response.isObject()) {
            return response;
        }
        String text = response.isString() ? response.asString()
                : result.path("choices").path(0).path("message").path("content").asString("");
        try {
            return jsonMapper.readTree(text);
        } catch (JacksonException e) {
            throw new ExternalApiException("The text model returned invalid JSON.", e);
        }
    }

    private JsonNode answerJson(JsonNode result) {
        return answerJson(result, jsonMapper);
    }

    /**
     * One term per input, same order. Each answer item repeats its "input", so we match on that
     * (safe even if the model reorders), falling back to the same position. If the model skipped
     * or blanked an item, that food keeps its original name: a usable search term beats failing
     * the whole scan.
     */
    static List<String> matchToInputs(List<String> inputs, JsonNode answer) {
        JsonNode items = answer.path("items");
        List<String> terms = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            String input = inputs.get(i);
            JsonNode match = items.path(i);
            for (JsonNode item : items) {
                if (input.equalsIgnoreCase(item.path("input").asString("").strip())) {
                    match = item;
                    break;
                }
            }
            String term = match.path("searchTerm").asString("").strip();
            terms.add(term.isEmpty() ? input : term);
        }
        return terms;
    }
}
