package com.bekob.nutriscan.scan;

import com.bekob.nutriscan.nutrition.CalculateRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/scan/text}: what the user typed, e.g. "two eggs and a banana".
 * 300 characters is a whole meal; the limit also keeps the AI call small and cheap.
 * Control characters (incl. line breaks) are rejected like everywhere else; the app turns line breaks into spaces.
 */
public record DescribeMealRequest(
        @NotBlank(message = "must not be empty")
        @Size(max = 300, message = "must be at most 300 characters")
        @Pattern(regexp = CalculateRequest.NO_CONTROL_CHARS, message = "must not contain control characters")
        String text) {
}
