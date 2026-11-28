package com.bekob.nutriscan.common;

/**
 * An external service (Cloudflare Workers AI, USDA FoodData Central, Open Food Facts) failed or answered
 * with something unusable. Not the client's fault, so it maps to HTTP 502 Bad Gateway.
 */
public class ExternalApiException extends RuntimeException {

    public ExternalApiException(String message) {
        super(message);
    }

    public ExternalApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
