package com.bekob.nutriscan.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.AiQuotaExceededException;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;

import tools.jackson.databind.json.JsonMapper;

/** Both AI models are fakes: tests run without network or quota. */
class MealScanServiceTest {

    private static final String VISION = "@cf/google/gemma-4-26b-a4b-it";
    private static final String TEXT = "@cf/mistralai/mistral-small-3.1-24b-instruct";
    private static final byte[] IMAGE = {1, 2, 3};

    private static final String PLATE = """
            {"isFood": true, "items": [
              {"name": "grilled chicken breast", "estimatedGrams": 150},
              {"name": "white rice", "estimatedGrams": "about 200 g"},
              {"name": "creamed spinach", "estimatedGrams": null}]}""";

    /** Text model fake: prefixes "usda " so we can see the terms were used. */
    private static final TextParser WORKING_TEXT = names -> new TextParser.SearchTermsResult(
            names.stream().map(n -> "usda " + n).toList(), TEXT);

    private MealScanService service(LabelScanServiceTest.FakeVision vision, TextParser text) {
        return new MealScanService(vision, new MealReadingParser(JsonMapper.builder().build()), text);
    }

    @Test
    void returnsItemsWithSearchTermsGramsAndBothModels() {
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");

        MealScanDto dto = service(vision, WORKING_TEXT).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.models().vision()).isEqualTo(VISION);
        assertThat(dto.models().text()).isEqualTo(TEXT);
        assertThat(dto.items()).extracting(MealScanDto.Item::detectedName)
                .containsExactly("grilled chicken breast", "white rice", "creamed spinach");
        assertThat(dto.items()).extracting(MealScanDto.Item::searchTerm)
                .containsExactly("usda grilled chicken breast", "usda white rice", "usda creamed spinach");
        assertThat(dto.items()).extracting(MealScanDto.Item::estimatedGrams).containsExactly(150, 200, null);
        assertThat(dto.warnings()).contains(MealScanService.ESTIMATE_WARNING)
                .anyMatch(w -> w.startsWith("No weight estimate for \"creamed spinach\""));
    }

    @Test
    void neverReturnsCaloriesEvenIfTheModelSendsThem() {
        var vision = new LabelScanServiceTest.FakeVision().answer("""
                {"isFood": true, "items": [{"name": "white rice", "estimatedGrams": 200, "kcal": 999}]}""", "stop");

        MealScanDto dto = service(vision, WORKING_TEXT).scanMeal(IMAGE, "image/jpeg");

        // MealScanDto.Item has no calorie field at all: the AI can't sneak a number in.
        assertThat(MealScanDto.Item.class.getRecordComponents()).extracting("name")
                .containsExactly("detectedName", "searchTerm", "estimatedGrams");
        assertThat(dto.items()).hasSize(1);
    }

    @Test
    void textModelFailureKeepsTheVisionResult() {
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");
        TextParser broken = names -> {
            throw new ExternalApiException("busy");
        };

        MealScanDto dto = service(vision, broken).scanMeal(IMAGE, "image/jpeg");

        assertThat(dto.models().text()).isNull();
        assertThat(dto.items()).extracting(MealScanDto.Item::searchTerm)
                .containsExactly("grilled chicken breast", "white rice", "creamed spinach");
        assertThat(dto.warnings()).anyMatch(w -> w.startsWith("Food names could not be optimized"));
    }

    @Test
    void usedUpQuotaIsNotHiddenByTheFallback() {
        var vision = new LabelScanServiceTest.FakeVision().answer(PLATE, "stop");
        TextParser noQuota = names -> {
            throw new AiQuotaExceededException("limit");
        };

        assertThatThrownBy(() -> service(vision, noQuota).scanMeal(IMAGE, "image/jpeg"))
                .isInstanceOf(AiQuotaExceededException.class);
    }

    @Test
    void photoWithoutFoodIsBadInput() {
        var vision = new LabelScanServiceTest.FakeVision().answer("{\"isFood\": false}", "stop");

        assertThatThrownBy(() -> service(vision, WORKING_TEXT).scanMeal(IMAGE, "image/jpeg"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("No food recognized");
    }

    @Test
    void retriesOnceOnInvalidJsonLikeTheLabelScan() {
        var vision = new LabelScanServiceTest.FakeVision()
                .answer("Here is what I see: rice and chicken.", "stop")
                .answer(PLATE, "stop");

        MealScanDto dto = service(vision, WORKING_TEXT).scanMeal(IMAGE, "image/jpeg");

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
}
