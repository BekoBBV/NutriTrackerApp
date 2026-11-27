package com.bekob.nutriscan.config;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * USDA FoodData Central settings, bound from {@code nutriscan.usda.*}.
 *
 * @param dataTypes  which USDA datasets to search (never "Branded": we want generic foods)
 * @param pageSize   how many search results to consider when picking the best match
 */
@Validated
@ConfigurationProperties("nutriscan.usda")
public record UsdaProperties(
        @NotBlank String baseUrl,
        @NotBlank String apiKey,
        @NotEmpty List<String> dataTypes,
        @Min(1) @Max(50) int pageSize) {

    /** Same .env clean-up as for Cloudflare: drop surrounding quotes and spaces. */
    public UsdaProperties {
        if (apiKey != null) {
            apiKey = apiKey.strip();
            if (apiKey.length() >= 2 && (apiKey.startsWith("\"") && apiKey.endsWith("\"")
                    || apiKey.startsWith("'") && apiKey.endsWith("'"))) {
                apiKey = apiKey.substring(1, apiKey.length() - 1).strip();
            }
        }
    }
}
