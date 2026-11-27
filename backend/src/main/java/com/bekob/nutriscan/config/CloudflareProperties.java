package com.bekob.nutriscan.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Everything the app needs to talk to Cloudflare Workers AI, bound from
 * {@code nutriscan.cloudflare.*} in application.properties.
 *
 * <p>{@code @Validated} makes startup fail immediately if a value is blank,
 * instead of failing later with a confusing 401 from Cloudflare.
 */
@Validated
@ConfigurationProperties("nutriscan.cloudflare")
public record CloudflareProperties(
        @NotBlank String baseUrl,
        @NotBlank String accountId,
        @NotBlank String apiToken,
        @NotNull @Valid Models models) {

    /** Model IDs from the Cloudflare catalog, kept in config because they change. */
    public record Models(
            @NotBlank String vision,
            @NotBlank String text,
            @NotBlank String whisper) {
    }
}
