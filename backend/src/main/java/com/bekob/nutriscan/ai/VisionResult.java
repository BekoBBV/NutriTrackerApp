package com.bekob.nutriscan.ai;

/**
 * What a vision model answered.
 *
 * @param text         the answer text (may be empty)
 * @param model        the model ID we called, e.g. "@cf/google/gemma-4-26b-a4b-it"
 * @param finishReason why the model stopped: "stop" = finished normally,
 *                     "length" = ran out of tokens (answer is cut off)
 */
public record VisionResult(String text, String model, String finishReason) {

    /** A cut-off answer can never be valid JSON, so callers treat it like a bad answer. */
    public boolean truncated() {
        return "length".equals(finishReason);
    }
}
