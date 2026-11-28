package com.bekob.nutriscan.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.nutrition.UsdaClient;
import com.bekob.nutriscan.nutrition.UsdaFood;
import com.bekob.nutriscan.nutrition.UsdaMatcher;

/**
 * Meal photo OR typed description -> list of foods with estimated grams and the USDA entry each
 * one will use. The photo path uses TWO Cloudflare models:
 * <ol>
 *   <li>vision model: which foods are on the plate and roughly how many grams;</li>
 *   <li>text model: (a) turns each name into a USDA search term, (b) picks the best of the
 *       real USDA search results for each food.</li>
 * </ol>
 * No calories here: the AI only RECOGNIZES and CHOOSES among USDA entries. The numbers come
 * from USDA in {@code /api/nutrition/calculate}, after the user has confirmed foods and grams.
 *
 * <p>Every step after the vision call has a fallback, because the vision result has already
 * cost quota: losing it to a hiccup in a later step would be wasteful. A used-up daily quota
 * ({@code AiQuotaExceededException}) is never hidden by a fallback.
 */
@Service
public class MealScanService {

    private static final Logger log = LoggerFactory.getLogger(MealScanService.class);

    static final String PROMPT = """
            You are looking at a photo of a meal.
            If the photo shows no food, answer exactly: {"isFood": false}
            Otherwise list each distinct food on the plate (at most 10). For each one give:
            - name: a short English name that includes how it is prepared if you can see it,
              e.g. "grilled chicken breast", "white rice", "roasted zucchini", "creamed spinach";
            - estimatedGrams: your estimate of the weight in grams of the portion you see.
            Do NOT estimate calories or nutrients. Do not list plates, cutlery or napkins.
            Answer with ONLY this JSON object, no markdown, no extra text:
            {"isFood": true, "items": [{"name": string, "estimatedGrams": number}]}
            """;

    static final String ESTIMATE_WARNING = "Gram amounts are AI estimates from the photo. Please check them before calculating.";
    static final String TEXT_ESTIMATE_WARNING = "Gram amounts are AI estimates from your description. Please check them before calculating.";
    static final String NO_FOOD_IN_TEXT = "No food found in this text. Name what you ate, e.g. \"two eggs and a banana\".";
    static final String MATCHED_BY_AI = "ai";
    static final String MATCHED_BY_RULE = "rule";

    private final VisionJsonReader visionReader;
    private final MealReadingParser parser;
    private final TextParser textParser;
    private final UsdaClient usdaClient;

    public MealScanService(VisionProvider visionProvider, MealReadingParser parser,
                           TextParser textParser, UsdaClient usdaClient) {
        this.visionReader = new VisionJsonReader(visionProvider);
        this.parser = parser;
        this.textParser = textParser;
        this.usdaClient = usdaClient;
    }

    public MealScanDto scanMeal(byte[] image, String mimeType) {
        // Step 1, vision model: recognize foods + estimate grams (one retry on bad JSON).
        VisionJsonReader.Read<MealReading> read = visionReader.read(image, mimeType, PROMPT, "meal", parser::parse);
        MealReading meal = read.value();
        if (!meal.food() || meal.items().isEmpty()) {
            throw new BadInputException("No food recognized in the photo. Try a photo from above with the whole plate visible.");
        }
        List<String> warnings = new ArrayList<>();
        warnings.add(ESTIMATE_WARNING);
        Matched matched = matchToUsda(meal.items(), warnings);
        return new MealScanDto(new MealScanDto.Models(read.model(), matched.textModel()), matched.items(),
                List.copyOf(warnings));
    }

    /**
     * Typed description ("two eggs and a banana") -> the same result as a meal photo, so the app
     * reuses its meal screen. The text model replaces the vision model in step 1 (foods + grams);
     * steps 2-4 are shared. There is no vision model, so {@code models.vision} is null.
     */
    public MealScanDto describeMeal(String text) {
        // Step 1, text model: foods + estimated grams. No fallback: without it there is nothing to show.
        TextParser.MealTextResult parsed = textParser.parseMealText(text);
        if (parsed.foods().isEmpty()) {
            throw new BadInputException(NO_FOOD_IN_TEXT);
        }
        List<MealReading.Item> foods = parsed.foods().stream()
                .map(f -> new MealReading.Item(f.name(), f.grams()))
                .toList();

        List<String> warnings = new ArrayList<>();
        warnings.add(TEXT_ESTIMATE_WARNING);
        Matched matched = matchToUsda(foods, warnings);
        return new MealScanDto(new MealScanDto.Models(null, parsed.model()), matched.items(), List.copyOf(warnings));
    }

    /** Result of steps 2-4: the items for the response and the text model that worked (or null). */
    private record Matched(List<MealScanDto.Item> items, String textModel) {
    }

    /** Steps 2-4, shared by photo and text: USDA search terms, real USDA candidates, the AI's pick. */
    private Matched matchToUsda(List<MealReading.Item> foods, List<String> warnings) {
        List<String> names = foods.stream().map(MealReading.Item::name).toList();
        for (MealReading.Item food : foods) {
            if (food.estimatedGrams() == null) {
                warnings.add("No weight estimate for \"" + food.name() + "\"; please enter the grams.");
            }
        }

        // Step 2, text model: names -> USDA search terms.
        List<String> searchTerms = names;
        String textModel = null;
        try {
            TextParser.SearchTermsResult terms = textParser.toUsdaSearchTerms(names);
            searchTerms = terms.searchTerms();
            textModel = terms.model();
        } catch (ExternalApiException e) {
            log.warn("Text model unavailable, using detected names as search terms: {}", e.getMessage());
            warnings.add("Food names could not be optimized for the USDA search; you may need to edit them.");
        }

        // Step 3, USDA: real candidate entries for every food (only ones with a kcal value).
        List<List<UsdaFood>> candidates = new ArrayList<>();
        try {
            for (String term : searchTerms) {
                candidates.add(usdaClient.search(term).stream().filter(f -> f.kcal() != null).toList());
            }
        } catch (ExternalApiException e) {
            log.warn("USDA unavailable during meal scan: {}", e.getMessage());
            warnings.add("USDA could not be reached, so no foods were matched yet. Calculating will try again.");
            candidates = foods.stream().map(f -> List.<UsdaFood>of()).toList();
        }

        // Step 4, text model: pick the best USDA entry per food (or the fallback rule).
        List<Match> matches = pickMatches(foods, searchTerms, candidates, textModel != null, warnings);

        List<MealScanDto.Item> items = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            MealReading.Item food = foods.get(i);
            Match m = matches.get(i);
            if (m.food() == null && !candidates.get(i).isEmpty()) {
                warnings.add("No good USDA match for \"" + food.name() + "\"; please edit the name.");
            }
            items.add(new MealScanDto.Item(food.name(), searchTerms.get(i), food.estimatedGrams(),
                    m.food() == null ? null : m.food().fdcId(),
                    m.food() == null ? null : m.food().description(),
                    m.food() == null ? null : m.by()));
        }
        return new Matched(List.copyOf(items), textModel);
    }

    /** One USDA food per meal item (food == null: no match), and how it was chosen. */
    private record Match(UsdaFood food, String by) {
    }

    private List<Match> pickMatches(List<MealReading.Item> foods, List<String> searchTerms,
                                    List<List<UsdaFood>> candidates, boolean textModelWorks, List<String> warnings) {
        // Ask the text model only about foods that have candidates; remember which item each question is.
        List<Integer> asked = new ArrayList<>();
        List<TextParser.PickQuestion> questions = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            if (!candidates.get(i).isEmpty()) {
                asked.add(i);
                questions.add(new TextParser.PickQuestion(foods.get(i).name(),
                        candidates.get(i).stream().map(UsdaFood::description).toList()));
            }
        }

        List<Match> matches = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            matches.add(new Match(null, null));
        }
        if (questions.isEmpty()) {
            return matches;
        }

        if (textModelWorks) {
            try {
                List<Integer> picks = textParser.pickBestOptions(questions).picks();
                for (int q = 0; q < asked.size(); q++) {
                    int item = asked.get(q);
                    // Don't trust the TextParser to return exactly one valid pick per question
                    // (a different implementation might not): missing or out of range = no pick.
                    int pick = q < picks.size() && picks.get(q) != null ? picks.get(q) : -1;
                    // -1 = the model found no option that is the same food: leave it unmatched.
                    if (pick >= 0 && pick < candidates.get(item).size()) {
                        matches.set(item, new Match(candidates.get(item).get(pick), MATCHED_BY_AI));
                    }
                }
                return matches;
            } catch (ExternalApiException e) {
                log.warn("Text model could not pick USDA matches, using the rule: {}", e.getMessage());
                warnings.add("USDA matches were chosen by a simple rule; please check them.");
            }
        }

        // Fallback: the simple, free rule.
        for (int item : asked) {
            Optional<UsdaFood> best = UsdaMatcher.pickBest(searchTerms.get(item), candidates.get(item));
            matches.set(item, new Match(best.orElse(null), MATCHED_BY_RULE));
        }
        return matches;
    }
}
