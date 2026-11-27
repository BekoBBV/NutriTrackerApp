package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

/**
 * The filter on its own, with fake requests: no server, no Spring context.
 * A real container gives the filter both the raw URI and the decoded path it routes on;
 * the mock requests set both, like Tomcat does.
 */
class AppKeyFilterTest {

    private static final String KEY = "test-key-0123456789abcdef";
    private final AppKeyFilter filter = new AppKeyFilter(KEY, JsonMapper.builder().build());

    /** @param rawUri as sent by the client, @param routedPath as decoded/normalized by the container */
    private MockHttpServletResponse run(String rawUri, String routedPath, String key, MockFilterChain chain)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", rawUri);
        request.setServletPath(routedPath);
        if (key != null) {
            request.addHeader(AppKeyFilter.HEADER, key);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void missingKeyIs401WithOurErrorJson() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = run("/api/log", "/api/log", null, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"UNAUTHORIZED\"").contains("X-App-Key");
        assertThat(chain.getRequest()).as("the controller is never reached").isNull();
    }

    @Test
    void wrongKeyIs401() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        assertThat(run("/api/scan/label", "/api/scan/label", "wrong-key", chain).getStatus()).isEqualTo(401);
        assertThat(run("/api/scan/label", "/api/scan/label", KEY + "x", chain).getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rightKeyPassesThrough() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = run("/api/log", "/api/log", KEY, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).as("the controller is reached").isNotNull();
    }

    @Test
    void healthCheckNeedsNoKey() throws Exception {
        MockFilterChain health = new MockFilterChain();
        assertThat(run("/api/health", "/api/health", null, health).getStatus()).isEqualTo(200);
        assertThat(health.getRequest()).isNotNull();
    }

    @Test
    void encodedPathCannotSkipTheFilter() throws Exception {
        // Found by code review and confirmed live: "/%61pi/log" is routed to /api/log.
        MockFilterChain chain = new MockFilterChain();

        assertThat(run("/%61pi/log", "/api/log", null, chain).getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void healthLookalikesAreNotOpen() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        assertThat(run("/api/healthz", "/api/healthz", null, chain).getStatus()).isEqualTo(401);
        assertThat(run("/api/health/", "/api/health/", null, chain).getStatus()).isEqualTo(401);
        // An encoded health path that routes somewhere else must not be treated as health.
        assertThat(run("/api/health", "/api/log", null, chain).getStatus()).isEqualTo(401);
    }
}
