package com.bekob.nutriscan.ai.cloudflare;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.common.ServerBusyException;
import com.bekob.nutriscan.config.CloudflareProperties;
import com.bekob.nutriscan.config.LimitsProperties;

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
    /** How long a scan waits for a free slot before answering "busy". */
    static final long SLOT_WAIT_SECONDS = 10;

    private final CloudflareClient client;
    private final String model;
    /**
     * Each call holds the image three times in memory (bytes, base64 text, request JSON): ~20 MB
     * for a 5 MB photo. On a 512 MB server only a few may run at once (security review).
     * Fair = first come, first served.
     */
    private final Semaphore slots;
    private final long slotWaitMillis;

    /** With two constructors, Spring must be told which one to use (otherwise startup fails). */
    @Autowired
    public CloudflareVisionProvider(CloudflareClient client, CloudflareProperties props, LimitsProperties limits) {
        this(client, props, limits, TimeUnit.SECONDS.toMillis(SLOT_WAIT_SECONDS));
    }

    /** For tests: a short wait, so "busy" can be tested without waiting 10 s. */
    CloudflareVisionProvider(CloudflareClient client, CloudflareProperties props, LimitsProperties limits,
                             long slotWaitMillis) {
        this.client = client;
        this.model = props.models().vision();
        this.slots = new Semaphore(limits.maxConcurrentScans(), true);
        this.slotWaitMillis = slotWaitMillis;
    }

    @Override
    public VisionResult analyze(byte[] image, String mimeType, String prompt) {
        acquireSlot();
        try {
            return callModel(image, mimeType, prompt);
        } finally {
            slots.release();
        }
    }

    private void acquireSlot() {
        try {
            if (!slots.tryAcquire(slotWaitMillis, TimeUnit.MILLISECONDS)) {
                throw new ServerBusyException("The server is busy with other scans. Please try again in a moment.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServerBusyException("The scan was interrupted. Please try again.");
        }
    }

    private VisionResult callModel(byte[] image, String mimeType, String prompt) {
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
