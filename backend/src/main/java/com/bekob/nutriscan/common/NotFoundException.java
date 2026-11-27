package com.bekob.nutriscan.common;

/** The requested thing doesn't exist (e.g. deleting an unknown log entry). Mapped to HTTP 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
