package com.bekob.nutriscan.common;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Turns every exception into the same {@link ErrorDto} JSON with the right status code,
 * so controllers stay free of try/catch and the app always gets a readable message.
 *
 * <pre>
 *   bad input          -> 400
 *   not found          -> 404
 *   external API fails -> 502
 *   too busy           -> 429
 *   AI quota used up   -> 503
 *   Spring's own errors (unknown URL, wrong method, ...) -> their own status (404, 405, 415...)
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

    /** @Valid failed on a JSON body: list every broken field, e.g. "items[0].grams: must be greater than 0". */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorDto> invalidBody(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT", "Invalid request: " + fields);
    }

    /** A URL parameter has the wrong type, e.g. {@code ?date=yesterday} or {@code /api/log/abc}. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorDto> badParameter(MethodArgumentTypeMismatchException e) {
        String expected = e.getRequiredType() == null ? "another type" : e.getRequiredType().getSimpleName();
        String hint = "LocalDate".equals(expected) ? " (use YYYY-MM-DD)" : "";
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT",
                "Invalid value '" + LogSafe.clean(String.valueOf(e.getValue())) + "' for '" + e.getName()
                        + "': expected " + expected + hint + ".");
    }

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ErrorDto> notFound(NotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", e.getMessage());
    }

    /** The body isn't valid JSON, or a field has the wrong type ("grams": "abc"). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorDto> unreadableBody(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "BAD_INPUT", "The request body is not valid JSON for this endpoint.");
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

    /** Too busy (AI scan slots, barcode budget): 429 + when to retry, as the exception says. */
    @ExceptionHandler(ServerBusyException.class)
    ResponseEntity<ErrorDto> busy(ServerBusyException e) {
        log.warn("Server busy: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()))
                .body(new ErrorDto("SERVER_BUSY", e.getMessage()));
    }

    /**
     * Last resort: never leak stack traces or internals to the client.
     *
     * <p>Because this catches {@code Exception}, it also receives Spring MVC's own exceptions
     * (unknown URL, GET instead of POST, JSON instead of multipart...). Those implement
     * {@link ErrorResponse} and already know their correct status, so we keep it instead of
     * turning a simple 404 into a 500.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorDto> unexpected(Exception e) {
        if (e instanceof ErrorResponse springError) {
            HttpStatusCode status = springError.getStatusCode();
            String detail = springError.getBody().getDetail();
            log.debug("Client error {}: {}", status.value(), LogSafe.clean(detail));
            return ResponseEntity.status(status).body(new ErrorDto(codeFor(status),
                    detail != null ? detail : "Request failed with HTTP " + status.value() + "."));
        }
        log.error("Unexpected error", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Something went wrong on the server.");
    }

    /** Machine-readable code for Spring's own client errors, e.g. 404 -> "NOT_FOUND". */
    private static String codeFor(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        if (known == null) {
            return "HTTP_" + status.value();
        }
        return known == HttpStatus.BAD_REQUEST ? "BAD_INPUT" : known.name();
    }

    private static ResponseEntity<ErrorDto> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorDto(code, message));
    }
}
