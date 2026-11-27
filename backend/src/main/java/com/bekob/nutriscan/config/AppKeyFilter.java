package com.bekob.nutriscan.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import com.bekob.nutriscan.common.ErrorDto;

import tools.jackson.databind.json.JsonMapper;

/**
 * Basic protection for a single-user student project: every {@code /api/**} request must carry
 * the right {@code X-App-Key} header, otherwise 401.
 *
 * <p>This is NOT real authentication: the key ships inside the app, so a determined person could
 * extract it. It stops random internet traffic from using up the AI quota and the database.
 *
 * <p>Which requests it sees is decided by the servlet container ({@code SecurityConfig} maps it
 * to {@code /api/*}). The only exception, {@code /api/health}, stays open: Render's health check and
 * the app's "wake up" call use it, and it reveals nothing ("ok" + server time).
 */
public class AppKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-App-Key";
    static final String OPEN_PATH = "/api/health";

    private final byte[] expectedKey;
    private final JsonMapper jsonMapper;

    public AppKeyFilter(String appKey, JsonMapper jsonMapper) {
        this.expectedKey = appKey.getBytes(StandardCharsets.UTF_8);
        this.jsonMapper = jsonMapper;
    }

    /**
     * Uses the DECODED, normalized path the container routes on (servlet path + path info),
     * never the raw request URI. Code review found that checking the raw URI let
     * "/%61pi/log" (= "/api/log" with an encoded "a") skip the filter while Spring still
     * routed it to the controller.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return OPEN_PATH.equals(routedPath(request));
    }

    static String routedPath(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        return request.getServletPath() + (pathInfo == null ? "" : pathInfo);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        // MessageDigest.isEqual compares in constant time: the time taken doesn't reveal how many
        // leading characters of a guess were right (a timing attack on a plain equals()).
        if (provided != null && MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(request, response);
            return;
        }
        // Filters run before Spring MVC, so @RestControllerAdvice can't help here: write the JSON ourselves.
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getWriter(),
                new ErrorDto("UNAUTHORIZED", "Missing or wrong " + HEADER + " header."));
    }
}
