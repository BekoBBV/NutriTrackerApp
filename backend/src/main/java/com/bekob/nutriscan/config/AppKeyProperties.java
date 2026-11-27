package com.bekob.nutriscan.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The shared secret the mobile app sends in the {@code X-App-Key} header
 * ({@code nutriscan.app-key}, from the APP_KEY env var). Startup fails if it is missing or short.
 */
@Validated
@ConfigurationProperties("nutriscan")
public record AppKeyProperties(@NotBlank @Size(min = 16) String appKey) {
}
