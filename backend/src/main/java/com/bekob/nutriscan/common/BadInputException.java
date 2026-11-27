package com.bekob.nutriscan.common;

/**
 * The client sent something we can't use (wrong file type, no label in the photo, ...).
 * Mapped to HTTP 400.
 */
public class BadInputException extends RuntimeException {

    public BadInputException(String message) {
        super(message);
    }
}
