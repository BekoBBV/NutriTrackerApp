package com.bekob.nutriscan.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Turns every exception into the same {@link ErrorDto} JSON with the right status code,
 * so controllers stay free of try/catch and the app always gets a readable message.
 *
 * <pre>
 *   bad input          -> 400
 *   external API fails -> 502
 *   AI quota used up   -> 503
 *   anything else      -> 500 (details only in the server log)
 * </pre>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BadInputException.class)
    ResponseEntity<ErrorDto> badInput(BadInputException e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT", e.getMessage());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<ErrorDto> missingPart(MissingServletRequestPartException e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT",
                "Missing file part '" + e.getRequestPartName() + "' in the multipart request.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorDto> tooLarge(MaxUploadSizeExceededException e) {
        return error(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "The image is larger than 5 MB.");
    }

    // MaxUploadSizeExceededException is a subclass of this one; Spring always picks the
    // most specific handler, so "too large" still gets its own message above.
    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ErrorDto> badMultipart(MultipartException e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT", "Expected a multipart/form-data upload.");
    }

    @ExceptionHandler(ExternalApiException.class)
    ResponseEntity<ErrorDto> externalApi(ExternalApiException e) {
        log.warn("External API failure: {}", e.getMessage(), e.getCause());
        return error(HttpStatus.BAD_GATEWAY, "EXTERNAL_API_ERROR", e.getMessage());
    }

    @ExceptionHandler(AiQuotaExceededException.class)
    ResponseEntity<ErrorDto> quota(AiQuotaExceededException e) {
        log.warn("AI quota exceeded: {}", e.getMessage());
        return error(HttpStatus.SERVICE_UNAVAILABLE, "AI_QUOTA_EXCEEDED", e.getMessage());
    }

    /** Last resort: never leak stack traces or internals to the client. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorDto> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Something went wrong on the server.");
    }

    private static ResponseEntity<ErrorDto> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorDto(code, message));
    }
}
