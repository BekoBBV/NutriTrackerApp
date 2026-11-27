package com.bekob.nutriscan.ai;

/**
 * "Look at an image and answer a prompt." That's all the rest of the app knows about vision AI.
 *
 * <p>Today the only implementation is Cloudflare Workers AI. Because services depend on this
 * interface and not on Cloudflare, another provider (e.g. a local model) would be one new
 * class, with no change to the scan logic or the tests.
 */
public interface VisionProvider {

    /**
     * @param image    raw image bytes (JPEG, PNG or WebP)
     * @param mimeType e.g. "image/jpeg"
     * @param prompt   instructions for the model
     * @return the model's text answer plus which model produced it
     */
    VisionResult analyze(byte[] image, String mimeType, String prompt);
}
