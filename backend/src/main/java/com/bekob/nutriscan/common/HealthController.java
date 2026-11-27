package com.bekob.nutriscan.common;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Is the backend up?" Used by the app to check the connection, and in Phase 4 to measure
 * the host's cold-start time. Deliberately touches no database and no AI (costs nothing).
 */
@RestController
public class HealthController {

    /** @param serverTime proves the answer is live, not cached */
    public record HealthDto(String status, String serverTime) {
    }

    @GetMapping("/api/health")
    public HealthDto health() {
        return new HealthDto("ok", Instant.now().toString());
    }
}
