package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

/** The filter on its own, with fake requests: no server, no Spring context. */
class AppKeyFilterTest {

    private static final String KEY = "test-key-0123456789abcdef";
    private final AppKeyFilter filter = new AppKeyFilter(KEY, JsonMapper.builder().build());

    private MockHttpServletResponse run(String path, String key, MockFilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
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

        MockHttpServletResponse response = run("/api/log", null, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"error\":\"UNAUTHORIZED\"").contains("X-App-Key");
        assertThat(chain.getRequest()).as("the controller is never reached").isNull();
    }

    @Test
    void wrongKeyIs401() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        assertThat(run("/api/scan/label", "wrong-key", chain).getStatus()).isEqualTo(401);
        assertThat(run("/api/scan/label", KEY + "x", chain).getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rightKeyPassesThrough() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = run("/api/log", KEY, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).as("the controller is reached").isNotNull();
    }

    @Test
    void healthCheckAndNonApiPathsNeedNoKey() throws Exception {
        MockFilterChain health = new MockFilterChain();
        assertThat(run("/api/health", null, health).getStatus()).isEqualTo(200);
        assertThat(health.getRequest()).isNotNull();

        MockFilterChain other = new MockFilterChain();
        run("/", null, other);
        assertThat(other.getRequest()).isNotNull();
    }

    @Test
    void healthSubPathsAreNotAccidentallyOpen() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        assertThat(run("/api/healthz", null, chain).getStatus()).isEqualTo(401);
        assertThat(run("/api/health/../log", null, chain).getStatus()).isEqualTo(401);
    }
}
