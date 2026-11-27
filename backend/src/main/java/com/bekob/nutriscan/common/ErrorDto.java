package com.bekob.nutriscan.common;

/**
 * The one error shape every endpoint returns, e.g.
 * {@code { "error": "AI_QUOTA_EXCEEDED", "message": "..." }}.
 *
 * @param error   stable machine-readable code the app can switch on
 * @param message human-readable text the app can show as-is
 */
public record ErrorDto(String error, String message) {
}
