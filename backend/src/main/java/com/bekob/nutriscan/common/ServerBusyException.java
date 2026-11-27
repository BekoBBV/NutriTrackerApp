package com.bekob.nutriscan.common;

/**
 * The server is at its limit right now (e.g. the maximum number of AI scans is already running).
 * Mapped to HTTP 429: try again in a moment.
 */
public class ServerBusyException extends RuntimeException {

    public ServerBusyException(String message) {
        super(message);
    }
}
