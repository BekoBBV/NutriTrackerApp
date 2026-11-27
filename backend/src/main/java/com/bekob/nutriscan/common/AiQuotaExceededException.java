package com.bekob.nutriscan.common;

/**
 * Cloudflare's free daily allocation (10,000 neurons, resets 00:00 UTC) is used up.
 * Mapped to HTTP 503: the service is temporarily unavailable, try again tomorrow.
 */
public class AiQuotaExceededException extends RuntimeException {

    public AiQuotaExceededException(String message) {
        super(message);
    }
}
