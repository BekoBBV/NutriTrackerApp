package com.bekob.nutriscan;

import java.time.Instant;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * TEMPORARY (Phase 0 only, delete in Phase 1).
 *
 * Exists only to prove that the iPhone (Expo Go) can reach this PC over Wi-Fi.
 * It returns a timestamp so we can see the response is live, not cached.
 */
@RestController
public class HelloController {

    @GetMapping("/hello")
    public Map<String, Object> hello() {
        // A Map is enough for a throwaway endpoint; real endpoints will return record DTOs.
        return Map.of(
                "message", "hello from NutriScan backend",
                "serverTime", Instant.now().toString());
    }
}
