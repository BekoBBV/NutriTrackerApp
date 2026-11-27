package com.bekob.nutriscan.ai.cloudflare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.ExternalApiException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CloudflareTextParserTest {

    private static final List<String> NAMES = List.of(
            "grilled chicken breast with mustard sauce", "white rice", "roasted zucchini", "creamed spinach");

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void readsTheRealMistralGuidedJsonAnswer() throws Exception {
        // Captured live on 2026-11-27 with guided_json: result.response is already an object.
        JsonNode result;
        try (InputStream in = getClass().getResourceAsStream("/cloudflare/mistral-normalize-names.json")) {
            result = jsonMapper.readTree(in);
        }

        JsonNode answer = CloudflareTextParser.answerJson(result, jsonMapper);

        assertThat(CloudflareTextParser.matchToInputs(NAMES, answer)).containsExactly(
                "chicken breast grilled", "rice white cooked", "zucchini cooked", "spinach creamed");
    }

    @Test
    void fallsBackToChoicesContentWhenResponseIsMissing() {
        JsonNode result = jsonMapper.readTree("""
                {"choices": [{"message": {"content": "{\\"items\\": [{\\"input\\": \\"white rice\\", \\"searchTerm\\": \\"rice white cooked\\"}]}"}}]}""");

        JsonNode answer = CloudflareTextParser.answerJson(result, jsonMapper);

        assertThat(CloudflareTextParser.matchToInputs(List.of("white rice"), answer)).containsExactly("rice white cooked");
    }

    @Test
    void matchesByInputEvenIfTheModelReordersAndKeepsNamesItSkipped() {
        JsonNode answer = jsonMapper.readTree("""
                {"items": [{"input": "Creamed spinach", "searchTerm": "spinach creamed"},
                           {"input": "white rice", "searchTerm": "  "}]}""");

        assertThat(CloudflareTextParser.matchToInputs(List.of("white rice", "creamed spinach", "roasted zucchini"), answer))
                .containsExactly(
                        "white rice",        // blank term -> original name
                        "spinach creamed",   // found by its input, although it came first
                        "roasted zucchini"); // missing -> original name
    }

    @Test
    void picksAreCheckedAgainstTheOptionsTheModelWasGiven() {
        List<TextParser.PickQuestion> questions = List.of(
                new TextParser.PickQuestion("white rice", List.of("glutinous", "no added fat")),
                new TextParser.PickQuestion("chicken breast", List.of("ground chicken")),
                new TextParser.PickQuestion("spinach", List.of("Spinach, creamed")),
                new TextParser.PickQuestion("zucchini", List.of("Squash, zucchini")),
                new TextParser.PickQuestion("bread", List.of("Bread, white")));
        // The real answer format seen live: one number per item, in order. Only 4 for 5 items.
        JsonNode answer = jsonMapper.readTree("{\"picks\": [1, -1, 0, 7]}");

        assertThat(CloudflareTextParser.picksFor(questions, answer)).containsExactly(
                1,
                -1,   // "none fits"
                0,
                -1,   // index 7 doesn't exist: "no pick", never a made-up entry
                -1);  // missing answer
    }

    @Test
    void cutOffAnswerIsReportedAsSuch() {
        // Seen live: guided decoding wrote spaces until max_tokens.
        JsonNode result = jsonMapper.readTree("""
                {"response": "{\\n  \\"picks\\": [      ", "choices": [{"finish_reason": "length"}]}""");

        assertThatThrownBy(() -> CloudflareTextParser.answerJson(result, jsonMapper))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("cut off");
    }

    @Test
    void invalidJsonTextIsAnExternalApiError() {
        JsonNode result = jsonMapper.readTree("{\"response\": \"Sure! Here are the terms: rice\"}");

        assertThatThrownBy(() -> CloudflareTextParser.answerJson(result, jsonMapper))
                .isInstanceOf(ExternalApiException.class);
    }
}
