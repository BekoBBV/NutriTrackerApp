package com.bekob.nutriscan.ai.cloudflare;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.config.CloudflareProperties;

import tools.jackson.databind.JsonNode;

/**
 * Vision via Cloudflare Workers AI (model from {@code nutriscan.cloudflare.models.vision},
 * currently Google Gemma 4, a non-Meta model because of the EU license issue).
 *
 * <p>The request format was proven with a real Bulgarian label in Phase 0:
 * OpenAI-style {@code messages}, the image as a base64 data URI, and thinking switched off.
 */
@Component
public class CloudflareVisionProvider implements VisionProvider {

    /** Enough for our JSON answers (~100 tokens) with a safety margin. */
    static final int MAX_TOKENS = 800;

    private final CloudflareClient client;
    private final String model;

    public CloudflareVisionProvider(CloudflareClient client, CloudflareProperties props) {
        this.client = client;
        this.model = props.models().vision();
    }

    @Override
    public VisionResult analyze(byte[] image, String mimeType, String prompt) {
        String dataUri = "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(image);

        Map<String, Object> body = Map.of(
                "messages", List.of(Map.of(
                        "role", "user",
                        "content", List.of(
                                Map.of("type", "text", "text", prompt),
                                Map.of("type", "image_url", "image_url", Map.of("url", dataUri))))),
                "max_tokens", MAX_TOKENS,
                // 0 = always pick the most likely token: we want reading, not creativity.
                "temperature", 0,
                // Gemma 4 "thinks" first by default. In Phase 0 that used up the whole token
                // budget and returned no answer; off = faster, cheaper, complete JSON.
                "chat_template_kwargs", Map.of("enable_thinking", false));

        return toVisionResult(client.run(model, body), model);
    }

    /**
     * Reads the OpenAI-style answer: {@code result.choices[0].message.content}.
     * Package-private and static so a unit test can feed it a saved real response.
     */
    static VisionResult toVisionResult(JsonNode result, String model) {
        JsonNode choice = result.path("choices").path(0);
        if (choice.isMissingNode()) {
            throw new ExternalApiException("The vision model returned no answer.");
        }
        return new VisionResult(
                choice.path("message").path("content").asString(""),
                model,
                choice.path("finish_reason").asString(""));
    }
}
