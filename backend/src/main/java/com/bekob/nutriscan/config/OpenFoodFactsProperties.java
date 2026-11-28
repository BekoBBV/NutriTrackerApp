package com.bekob.nutriscan.config;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Open Food Facts settings, bound from {@code nutriscan.openfoodfacts.*}. No key: the API is free.
 *
 * @param userAgent Open Food Facts asks every app to identify itself as "AppName/Version (contact)".
 *                  Berk chose no contact address (Phase 7): "NutriScan/1.0 (student project)".
 */
@Validated
@ConfigurationProperties("nutriscan.openfoodfacts")
public record OpenFoodFactsProperties(
        @NotBlank String baseUrl,
        @NotBlank String userAgent) {
}
