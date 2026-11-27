package com.bekob.nutriscan.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;

import com.bekob.nutriscan.common.ErrorDto;

import tools.jackson.databind.json.JsonMapper;

/**
 * Filters run before Spring MVC, so the @RestControllerAdvice can't format their errors.
 * This writes the same {@code {error, message}} JSON the rest of the API uses.
 */
final class FilterErrors {

    private FilterErrors() {
    }

    static void write(HttpServletResponse response, JsonMapper jsonMapper, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getWriter(), new ErrorDto(code, message));
    }
}
