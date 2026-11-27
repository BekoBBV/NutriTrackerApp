package com.bekob.nutriscan.scan;

import java.util.Optional;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.ExternalApiException;

/**
 * The retry policy for "ask the vision model for JSON", shared by label and meal scans:
 * <ul>
 *   <li>answer cut off (ran out of tokens) -> fail at once: the identical request at
 *       temperature 0 would be cut off again, a retry would only burn quota;</li>
 *   <li>answer not parseable -> retry exactly once (a second answer can be phrased differently);</li>
 *   <li>never loop.</li>
 * </ul>
 */
final class VisionJsonReader {

    private static final Logger log = LoggerFactory.getLogger(VisionJsonReader.class);

    /** First try + exactly one retry. Every call costs free-quota neurons. */
    static final int MAX_ATTEMPTS = 2;

    private final VisionProvider visionProvider;

    VisionJsonReader(VisionProvider visionProvider) {
        this.visionProvider = visionProvider;
    }

    /** A parsed answer plus the ID of the model that produced it. */
    record Read<T>(T value, String model) {
    }

    /**
     * @param what   used in log lines and error messages, e.g. "label"
     * @param parser model text -> value, or empty if the text is unusable
     */
    <T> Read<T> read(byte[] image, String mimeType, String prompt, String what,
                     Function<String, Optional<T>> parser) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            VisionResult result = visionProvider.analyze(image, mimeType, prompt);
            if (result.truncated()) {
                log.warn("{} answer from {} was cut off (finish_reason=length)", what, result.model());
                throw new ExternalApiException("The AI's answer was cut off. Please try again with a closer photo.");
            }
            Optional<T> value = parser.apply(result.text());
            if (value.isPresent()) {
                return new Read<>(value.get(), result.model());
            }
            log.warn("Unusable {} answer from {} (attempt {}/{})", what, result.model(), attempt, MAX_ATTEMPTS);
        }
        throw new ExternalApiException("The AI couldn't read the " + what
                + " (invalid answer twice). Please try another photo.");
    }
}
