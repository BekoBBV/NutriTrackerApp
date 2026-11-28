package com.bekob.nutriscan.scan;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.nutrition.UsdaFoodMatcher;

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

    private final VisionJsonReader visionReader;
    private final MealReadingParser parser;
    private final TextParser textParser;
    private final UsdaFoodMatcher foodMatcher;

    public MealScanService(VisionProvider visionProvider, MealReadingParser parser,
                           TextParser textParser, UsdaFoodMatcher foodMatcher) {
        this.visionReader = new VisionJsonReader(visionProvider);
        this.parser = parser;
        this.textParser = textParser;
        this.foodMatcher = foodMatcher;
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

    /** Steps 2-4, shared by photo and text (and by Calculate): see {@link UsdaFoodMatcher}. */
    private Matched matchToUsda(List<MealReading.Item> foods, List<String> warnings) {
        for (MealReading.Item food : foods) {
            if (food.estimatedGrams() == null) {
                warnings.add("No weight estimate for \"" + food.name() + "\"; please enter the grams.");
            }
        }

        UsdaFoodMatcher.Result result = foodMatcher.match(
                foods.stream().map(MealReading.Item::name).toList(), warnings, true);

        List<MealScanDto.Item> items = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++) {
            MealReading.Item food = foods.get(i);
            UsdaFoodMatcher.Match m = result.matches().get(i);
            if (m.food() == null && m.hadCandidates()) {
                warnings.add("No good USDA match for \"" + food.name() + "\"; please edit the name.");
            }
            items.add(new MealScanDto.Item(food.name(), m.searchTerm(), food.estimatedGrams(),
                    m.food() == null ? null : m.food().fdcId(),
                    m.food() == null ? null : m.food().description(),
                    m.food() == null ? null : m.matchedBy()));
        }
        return new Matched(List.copyOf(items), result.textModel());
    }
}
