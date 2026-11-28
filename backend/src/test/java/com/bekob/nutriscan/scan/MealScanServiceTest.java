package com.bekob.nutriscan.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.AiQuotaExceededException;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.nutrition.UsdaClient;
import com.bekob.nutriscan.nutrition.UsdaFood;
import com.bekob.nutriscan.nutrition.UsdaFoodMatcher;

import tools.jackson.databind.json.JsonMapper;

/** Both AI models and USDA are fakes: tests run without network or quota. */
class MealScanServiceTest {

    private static final String VISION = "@cf/google/gemma-4-26b-a4b-it";
    private static final String TEXT = "@cf/mistralai/mistral-small-3.1-24b-instruct";
    private static final byte[] IMAGE = {1, 2, 3};

    private static final String PLATE = """
            {"isFood": true, "items": [
              {"name": "white rice", "estimatedGrams": "about 200 g"},
              {"name": "pan-seared chicken breast", "estimatedGrams": 150},
              {"name": "creamed spinach", "estimatedGrams": null}]}""";

    // Real USDA results seen live on 2026-11-27 (trimmed).
    private static final UsdaFood RICE_GLUTINOUS = food(2708422, "Rice, white, cooked, glutinous", 96.0);
    private static final UsdaFood RICE_PLAIN = food(2708408, "Rice, white, cooked, no added fat", 129.0);
    private static final UsdaFood CHICKEN_GROUND = food(171117, "Chicken, ground, crumbles, cooked, pan-browned", 189.0);
    private static final UsdaFood SPINACH = food(2709628, "Spinach, creamed", 90.0);

    private static UsdaFood food(long id, String description, Double kcal) {
        return new UsdaFood(id, description, "Survey (FNDDS)", kcal, 1.0, 1.0, 1.0, null);
    }

    /**
     * Text model fake: search terms = "t:" + name; picks come from a script.
     * Throws the given exception from the chosen step to simulate outages.
     */
    static class FakeText implements TextParser {
        List<Integer> picks = List.of();
        RuntimeException failTerms;
        RuntimeException failPicks;
        RuntimeException failMealText;
        List<FoodAmount> mealText = List.of();
        final List<List<PickQuestion>> askedPicks = new ArrayList<>();

        @Override
        public MealTextResult parseMealText(String description) {
            if (failMealText != null) {
                throw failMealText;
            }
            return new MealTextResult(mealText, TEXT);
        }

        @Override
        public SearchTermsResult toUsdaSearchTerms(List<String> names) {
            if (failTerms != null) {
                throw failTerms;
            }
            return new SearchTermsResult(names.stream().map(n -> "t:" + n).toList(), TEXT);
        }

        @Override
        public PickResult pickBestOptions(List<PickQuestion> questions) {
            askedPicks.add(questions);
            if (failPicks != null) {
                throw failPicks;
            }
            return new PickResult(picks, TEXT);
        }
    }

    private final UsdaClient usda = mock(UsdaClient.class);
    private final FakeText text = new FakeText();

    @BeforeEach
    void usdaReturnsLiveLikeCandidates() {
        when(usda.search("t:white rice")).thenReturn(List.of(RICE_GLUTINOUS, RICE_PLAIN));
        when(usda.search("t:pan-seared chicken breast")).thenReturn(List.of(CHICKEN_GROUND));
        when(usda.search("t:creamed spinach")).thenReturn(List.of(SPINACH));
    }

    private MealScanService service(LabelScanServiceTest.FakeVision vision) {
        return new MealScanService(vision, new MealReadingParser(JsonMapper.builder().build()), text,
                new UsdaFoodMatcher(text, usda));
    }

    @Test
    void aiPicksAmongRealUsdaEntriesAndBothModelsAreReported() {
        text.picks = List.of(1, -1, 0); // plain rice; "no option is chicken breast"; spinach
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.models().vision()).isEqualTo(VISION);
        assertThat(dto.models().text()).isEqualTo(TEXT);
        assertThat(dto.items()).extracting(MealScanDto.Item::detectedName)
                .containsExactly("white rice", "pan-seared chicken breast", "creamed spinach");
        assertThat(dto.items()).extracting(MealScanDto.Item::estimatedGrams).containsExactly(200, 150, null);
        assertThat(dto.items()).extracting(MealScanDto.Item::usdaDescription)
                .containsExactly("Rice, white, cooked, no added fat", null, "Spinach, creamed");
        assertThat(dto.items()).extracting(MealScanDto.Item::matchedBy).containsExactly("ai", null, "ai");
        assertThat(dto.warnings())
                .contains(MealScanService.ESTIMATE_WARNING)
                .anyMatch(w -> w.startsWith("No weight estimate for \"creamed spinach\""))
                .anyMatch(w -> w.startsWith("No good USDA match for \"pan-seared chicken breast\""));
        // The model was shown the food as seen on the plate plus the real USDA names.
        assertThat(text.askedPicks.getFirst().getFirst().options())
                .containsExactly("Rice, white, cooked, glutinous", "Rice, white, cooked, no added fat");
    }

    @Test
    void neverReturnsCaloriesEvenIfTheModelSendsThem() {
        text.picks = List.of(1);
        var vision = new LabelScanServiceTest.FakeVision().answer("""
                {"isFood": true, "items": [{"name": "white rice", "estimatedGrams": 200, "kcal": 999}]}""", "stop");

        service(vision).scanMeal(IMAGE, "image/jpeg");

        // MealScanDto.Item has no calorie field at all: the AI can't sneak a number in.
        assertThat(MealScanDto.Item.class.getRecordComponents()).extracting("name")
                .doesNotContain("kcal", "calories", "energy");
    }

    @Test
    void shortOrOutOfRangePickListMeansNoMatchNotACrash() {
        // Code review finding: a TextParser returning fewer picks than questions crashed the scan.
        text.picks = List.of(9); // one pick for three foods, and out of range too
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.items()).hasSize(3).allMatch(i -> i.usdaFdcId() == null);
    }

    @Test
    void failedPickFallsBackToTheRule() {
        text.failPicks = new ExternalApiException("busy");
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.items()).extracting(MealScanDto.Item::matchedBy).containsOnly("rule");
        // The rule's known weakness, kept visible: first full match = glutinous rice.
        assertThat(dto.items().getFirst().usdaDescription()).isEqualTo("Rice, white, cooked, glutinous");
        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("USDA matches were chosen by a simple rule"));
    }

    @Test
    void failedSearchTermsKeepTheVisionResultAndSkipTheAiPick() {
        text.failTerms = new ExternalApiException("busy");
        when(usda.search(anyString())).thenReturn(List.of());
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.models().text()).isNull();
        assertThat(dto.items()).extracting(MealScanDto.Item::searchTerm)
                .containsExactly("white rice", "pan-seared chicken breast", "creamed spinach");
        assertThat(text.askedPicks).isEmpty();
        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("Food names could not be optimized"));
    }

    @Test
    void usdaOutageStillReturnsTheFoods() {
        when(usda.search(anyString())).thenThrow(new ExternalApiException("USDA down"));
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.items()).hasSize(3).allMatch(i -> i.usdaFdcId() == null);
        assertThat(text.askedPicks).isEmpty();
        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("USDA could not be reached"));
    }

    @Test
    void usedUpQuotaIsNotHiddenByAnyFallback() {
        text.failPicks = new AiQuotaExceededException("limit");
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        assertThatThrownBy(() -> service(vision).scanMeal(IMAGE, "image/jpeg"))
                .isInstanceOf(AiQuotaExceededException.class);
    }

    @Test
    void photoWithoutFoodIsBadInput() {
        var vision = new LabelScanServiceTest.FakeVision().answer("{\"isFood\": false}", "stop");

        assertThatThrownBy(() -> service(vision).scanMeal(IMAGE, "image/jpeg"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("No food recognized");
    }

    @Test
    void retriesOnceOnInvalidJsonLikeTheLabelScan() {
        text.picks = List.of(1, 0, 0);
        var vision = new LabelScanServiceTest.FakeVision()
                .answer("Here is what I see: rice and chicken.", "stop")
                .answer(PLATE, "stop");

        MealScanDto dto = service(vision).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.items()).hasSize(3);
        assertThat(vision.calls).isEqualTo(2);
    }

    @Test
    void parserSkipsNamelessItemsAndCapsTheList() {
        MealReadingParser parser = new MealReadingParser(JsonMapper.builder().build());
        StringBuilder many = new StringBuilder("{\"items\": [{\"estimatedGrams\": 50}");
        for (int i = 0; i < 15; i++) {
            many.append(", {\"name\": \"food ").append(i).append("\", \"estimatedGrams\": 0}");
        }
        many.append("]}");

        MealReading reading = parser.parse(many.toString()).orElseThrow();

        assertThat(reading.items()).hasSize(MealReadingParser.MAX_ITEMS);
        assertThat(reading.items().getFirst().name()).isEqualTo("food 0");
        assertThat(reading.items().getFirst().estimatedGrams()).as("0 g = no estimate").isNull();
        assertThat(parser.parse("{\"isFood\": true}")).as("food but no list").isEmpty();
    }

    // ---- Phase 6: typed description ----

    @Test
    void describedMealGoesThroughTheSameUsdaPipeline() {
        text.mealText = List.of(new TextParser.FoodAmount("white rice", 200), new TextParser.FoodAmount("creamed spinach", null));
        text.picks = List.of(1, 0);
        var noVision = new LabelScanServiceTest.FakeVision(); // must never be called

        MealScanDto dto = service(noVision).describeMeal("a bowl of rice and some creamed spinach");

        assertThat(noVision.calls).isZero();
        assertThat(dto.models().vision()).isNull();
        assertThat(dto.models().text()).isEqualTo(TEXT);
        assertThat(dto.items()).extracting(MealScanDto.Item::searchTerm).containsExactly("t:white rice", "t:creamed spinach");
        assertThat(dto.items()).extracting(MealScanDto.Item::estimatedGrams).containsExactly(200, null);
        assertThat(dto.items()).extracting(MealScanDto.Item::usdaDescription)
                .containsExactly("Rice, white, cooked, no added fat", "Spinach, creamed");
        assertThat(dto.warnings())
                .contains(MealScanService.TEXT_ESTIMATE_WARNING)
                .doesNotContain(MealScanService.ESTIMATE_WARNING)
                .anyMatch(w -> w.startsWith("No weight estimate for \"creamed spinach\""));
    }

    @Test
    void textWithoutFoodIsBadInput() {
        text.mealText = List.of();

        assertThatThrownBy(() -> service(new LabelScanServiceTest.FakeVision()).describeMeal("I went for a run"))
                .isInstanceOf(BadInputException.class)
                .hasMessage(MealScanService.NO_FOOD_IN_TEXT);
    }

    @Test
    void aFailingTextModelInStepOneIsReportedNotHidden() {
        // Unlike later steps there is no fallback: without step 1 there is nothing to show.
        text.failMealText = new ExternalApiException("The text model's answer was cut off.");

        assertThatThrownBy(() -> service(new LabelScanServiceTest.FakeVision()).describeMeal("pizza"))
                .isInstanceOf(ExternalApiException.class);
    }

    @Test
    void textModelOutageInLaterStepsStillKeepsTheFoods() {
        text.mealText = List.of(new TextParser.FoodAmount("white rice", 200));
        text.failTerms = new ExternalApiException("busy");
        when(usda.search(anyString())).thenReturn(List.of());

        MealScanDto dto = service(new LabelScanServiceTest.FakeVision()).describeMeal("rice");

        assertThat(dto.items()).extracting(MealScanDto.Item::detectedName).containsExactly("white rice");
        assertThat(dto.models().text()).isEqualTo(TEXT); // step 1 worked, so the model is still reported
    }
}
