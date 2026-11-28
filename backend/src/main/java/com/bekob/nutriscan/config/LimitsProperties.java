package com.bekob.nutriscan.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * Abuse limits ({@code nutriscan.limits.*}). The app key ships inside the app (Phase 5), so anyone
 * who extracts it could otherwise burn the free AI quota in a minute or run the server out of memory
 * (security review, 2026-11-27). The numbers are generous for one real user.
 *
 * @param scansPerMinute        AI scans per client IP and minute (a meal scan costs ~35 of 10,000 daily neurons)
 * @param calculationsPerMinute /api/nutrition calls per IP and minute (each can make up to 20 USDA searches and,
 *                              for renamed foods, use AI for at most 5 of them)
 * @param writesPerMinute       other POST/PUT/DELETE per IP and minute (log entries, profile)
 * @param readsPerMinute        GET requests per IP and minute
 * @param productLookupsPerMinute barcode lookups per minute, counted per client IP AND for the whole server
 *                              (Open Food Facts allows 15 per minute per IP, and every lookup comes from our
 *                              one server IP; Phase 7, shared budget added in the Phase 8 code review)
 * @param maxConcurrentScans    AI scans running at the same time (each holds ~20 MB: image, base64, JSON)
 * @param maxJsonBody           largest accepted JSON request body (our biggest real body is ~3 KB)
 */
@Validated
@ConfigurationProperties("nutriscan.limits")
public record LimitsProperties(
        @Min(1) int scansPerMinute,
        @Min(1) int calculationsPerMinute,
        @Min(1) int writesPerMinute,
        @Min(1) int readsPerMinute,
        @Min(1) int productLookupsPerMinute,
        @Min(1) int maxConcurrentScans,
        @NotNull DataSize maxJsonBody) {
}
