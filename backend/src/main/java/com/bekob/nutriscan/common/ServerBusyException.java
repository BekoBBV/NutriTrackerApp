package com.bekob.nutriscan.common;

/**
 * The server is at its limit right now (e.g. the maximum number of AI scans is already running).
 * Mapped to HTTP 429: try again in a moment.
 */
public class ServerBusyException extends RuntimeException {

    /** Default wait for a busy AI scan slot. */
    public static final int DEFAULT_RETRY_AFTER_SECONDS = 5;

    private final int retryAfterSeconds;

    public ServerBusyException(String message) {
        this(message, DEFAULT_RETRY_AFTER_SECONDS);
    }

    /** @param retryAfterSeconds sent as the Retry-After header, so the app knows how long to wait */
    public ServerBusyException(String message, int retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public int getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
