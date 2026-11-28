package com.bekob.nutriscan.config;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.json.JsonMapper;

/**
 * Simple per-IP rate limit for {@code /api/*}: at most N requests per minute and kind of request,
 * otherwise 429 with a Retry-After header (security review, 2026-11-27).
 *
 * <p>Why: the app key is inside the app (Phase 5), so it can be extracted. Without a limit, one script
 * could use the whole free AI quota in about a minute, or flood the database.
 *
 * <p>How: a "fixed window" counter per (IP, kind, minute) in memory. Simple and enough for one
 * server instance; it resets on restart, which is fine for this purpose. The client IP comes from
 * Render's proxy via X-Forwarded-For ({@code server.forward-headers-strategy=native}); a client
 * can't fake it, because Tomcat only trusts the header from internal proxy addresses.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    /** Above this many tracked windows, old ones are dropped (keeps memory bounded under a flood). */
    static final int CLEANUP_THRESHOLD = 10_000;

    enum Kind { SCAN, CALCULATE, PRODUCT, WRITE, READ }

    private final LimitsProperties limits;
    private final Clock clock;
    private final JsonMapper jsonMapper;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /** Requests counted in one minute for one (IP, kind). Only changed inside ConcurrentHashMap.compute. */
    private static final class Window {
        final long minute;
        int count;

        Window(long minute) {
            this.minute = minute;
        }
    }

    public RateLimitFilter(LimitsProperties limits, Clock clock, JsonMapper jsonMapper) {
        this.limits = limits;
        this.clock = clock;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Render's health checks must never be throttled.
        return AppKeyFilter.OPEN_PATH.equals(AppKeyFilter.routedPath(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Kind kind = kindOf(request);
        long minute = clock.millis() / 60_000;
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(w -> w.minute < minute);
        }

        // compute() runs atomically per key, so two parallel requests can't both see "count 9 of 10".
        Window w = windows.compute(request.getRemoteAddr() + "|" + kind, (key, old) -> {
            Window current = (old == null || old.minute != minute) ? new Window(minute) : old;
            current.count++;
            return current;
        });

        if (w.count > limitFor(kind)) {
            long secondsLeft = 60 - (clock.millis() / 1000) % 60;
            response.setHeader("Retry-After", String.valueOf(secondsLeft));
            FilterErrors.write(response, jsonMapper, 429, "TOO_MANY_REQUESTS",
                    "Too many requests. Please wait " + secondsLeft + " seconds.");
            return;
        }
        chain.doFilter(request, response);
    }

    static Kind kindOf(HttpServletRequest request) {
        String path = AppKeyFilter.routedPath(request);
        String method = request.getMethod();
        if (path.startsWith("/api/scan/")) {
            return Kind.SCAN;
        }
        if (path.startsWith("/api/nutrition/")) {
            return Kind.CALCULATE;
        }
        if (path.startsWith("/api/products/")) {
            return Kind.PRODUCT;
        }
        return "GET".equals(method) || "HEAD".equals(method) ? Kind.READ : Kind.WRITE;
    }

    private int limitFor(Kind kind) {
        return switch (kind) {
            case SCAN -> limits.scansPerMinute();
            case CALCULATE -> limits.calculationsPerMinute();
            case PRODUCT -> limits.productLookupsPerMinute();
            case WRITE -> limits.writesPerMinute();
            case READ -> limits.readsPerMinute();
        };
    }
}
