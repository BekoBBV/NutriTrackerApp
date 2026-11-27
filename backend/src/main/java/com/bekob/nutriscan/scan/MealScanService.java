package com.bekob.nutriscan.scan;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;

/**
 * Meal photo -> list of foods with estimated grams. Uses TWO Cloudflare models:
 * <ol>
 *   <li>vision model: which foods are on the plate and roughly how many grams;</li>
 *   <li>text model: turns each name into a USDA search term.</li>
 * </ol>
 * No calories here: the AI only RECOGNIZES. Numbers come later from USDA, after the user
 * has confirmed the foods and grams.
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

    private final VisionJsonReader visionReader;
    private final MealReadingParser parser;
    private final TextParser textParser;

    public MealScanService(VisionProvider visionProvider, MealReadingParser parser, TextParser textParser) {
        this.visionReader = new VisionJsonReader(visionProvider);
        this.parser = parser;
        this.textParser = textParser;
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
        List<String> names = meal.items().stream().map(MealReading.Item::name).toList();

        // Step 2, text model: names -> USDA search terms.
        List<String> searchTerms;
        String textModel;
        try {
            TextParser.SearchTermsResult terms = textParser.toUsdaSearchTerms(names);
            searchTerms = terms.searchTerms();
            textModel = terms.model();
        } catch (ExternalApiException e) {
            // The vision result already cost quota; don't throw it away because step 2 failed.
            // The detected names are still usable search terms, just less precise.
            // (A used-up daily quota is a different exception and is NOT caught here.)
            log.warn("Text model unavailable, using detected names as search terms: {}", e.getMessage());
            searchTerms = names;
            textModel = null;
            warnings.add("Food names could not be optimized for the USDA search; you may need to edit them.");
        }

        List<MealScanDto.Item> items = new ArrayList<>();
        for (int i = 0; i < meal.items().size(); i++) {
            MealReading.Item item = meal.items().get(i);
            items.add(new MealScanDto.Item(item.name(), searchTerms.get(i), item.estimatedGrams()));
            if (item.estimatedGrams() == null) {
                warnings.add("No weight estimate for \"" + item.name() + "\"; please enter the grams.");
            }
        }
        return new MealScanDto(new MealScanDto.Models(read.model(), textModel), List.copyOf(items), List.copyOf(warnings));
    }
}
