package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;

import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTest {

    /** A clock the test can move forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-27T10:00:10Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    // Small limits so the tests stay short: 2 scans, 3 calculations, 2 writes, 4 reads per minute.
    private final LimitsProperties limits = new LimitsProperties(2, 3, 2, 4, 1, 2, DataSize.ofKilobytes(64));
    private final TestClock clock = new TestClock();
    private final RateLimitFilter filter = new RateLimitFilter(limits, clock, JsonMapper.builder().build());

    private int status(String method, String path, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void allowsUpToTheLimitThen429WithRetryAfter() throws Exception {
        assertThat(status("POST", "/api/scan/meal", "1.1.1.1")).isEqualTo(200);
        assertThat(status("POST", "/api/scan/label", "1.1.1.1")).isEqualTo(200);

        MockHttpServletRequest third = new MockHttpServletRequest("POST", "/api/scan/meal");
        third.setServletPath("/api/scan/meal");
        third.setRemoteAddr("1.1.1.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(third, response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString()).contains("TOO_MANY_REQUESTS");
        assertThat(response.getHeader("Retry-After")).isEqualTo("50"); // 10:00:10 -> next minute in 50 s
        assertThat(chain.getRequest()).as("the controller is not reached").isNull();
    }

    @Test
    void countsPerIpAndPerKindSeparately() throws Exception {
        status("POST", "/api/scan/meal", "1.1.1.1");
        status("POST", "/api/scan/meal", "1.1.1.1");

        assertThat(status("POST", "/api/scan/meal", "2.2.2.2")).as("other client").isEqualTo(200);
        assertThat(status("GET", "/api/log", "1.1.1.1")).as("reads have their own budget").isEqualTo(200);
        assertThat(status("POST", "/api/nutrition/calculate", "1.1.1.1")).as("calculations too").isEqualTo(200);
    }

    @Test
    void theNextMinuteStartsFresh() throws Exception {
        status("POST", "/api/log", "1.1.1.1");
        status("POST", "/api/log", "1.1.1.1");
        assertThat(status("DELETE", "/api/log/1", "1.1.1.1")).as("3rd write").isEqualTo(429);

        clock.now = clock.now.plusSeconds(60);

        assertThat(status("POST", "/api/log", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void healthChecksAreNeverLimited() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(status("GET", "/api/health", "10.0.0.1")).isEqualTo(200);
        }
    }

    @Test
    void classifiesRequests() {
        assertThat(kind("POST", "/api/scan/label")).isEqualTo(RateLimitFilter.Kind.SCAN);
        assertThat(kind("POST", "/api/nutrition/calculate")).isEqualTo(RateLimitFilter.Kind.CALCULATE);
        assertThat(kind("GET", "/api/products/90162602")).isEqualTo(RateLimitFilter.Kind.PRODUCT);
        assertThat(kind("GET", "/api/nutrition/search")).isEqualTo(RateLimitFilter.Kind.CALCULATE);
        assertThat(kind("PUT", "/api/profile")).isEqualTo(RateLimitFilter.Kind.WRITE);
        assertThat(kind("DELETE", "/api/log/3")).isEqualTo(RateLimitFilter.Kind.WRITE);
        assertThat(kind("GET", "/api/log/week")).isEqualTo(RateLimitFilter.Kind.READ);
    }

    private static RateLimitFilter.Kind kind(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        return RateLimitFilter.kindOf(request);
    }
}
