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

    /**
     * .env is read with .properties rules, which keep quotes and trailing spaces.
     * A token written as CF_API_TOKEN="abc " would be sent as "\"abc \"" and get a 401,
     * so we remove that noise here (validation runs after this constructor).
     */
    public CloudflareProperties {
        accountId = clean(accountId);
        apiToken = clean(apiToken);
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) {
            v = v.substring(1, v.length() - 1).strip();
        }
        return v;
    }

    /** Model IDs from the Cloudflare catalog, kept in config because they change. */
    public record Models(
            @NotBlank String vision,
            @NotBlank String text,
            @NotBlank String whisper) {
    }
}
