package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.http.HttpServletRequest;

import tools.jackson.databind.json.JsonMapper;

class BodySizeLimitFilterTest {

    private final BodySizeLimitFilter filter = new BodySizeLimitFilter(100, JsonMapper.builder().build());

    /** A JSON request; {@code declareLength=false} simulates a chunked upload (no Content-Length = -1). */
    private static MockHttpServletRequest json(byte[] body, boolean declareLength) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/log") {
            @Override
            public long getContentLengthLong() {
                return declareLength ? super.getContentLengthLong() : -1;
            }
        };
        request.setContentType("application/json");
        request.setContent(body);
        return request;
    }

    @Test
    void declaredOversizedBodyIs413WithoutReadingIt() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(json(new byte[101], true), response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("BODY_TOO_LARGE");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void undeclaredOversizedBodyStopsWhileReading() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(json(new byte[500], false), new MockHttpServletResponse(), chain);

        HttpServletRequest passedOn = (HttpServletRequest) chain.getRequest();
        assertThatThrownBy(() -> passedOn.getInputStream().readAllBytes())
                .isInstanceOf(IOException.class)
                .hasMessageContaining("larger than 100");
    }

    @Test
    void theReaderIsLimitedToo() throws Exception {
        // Code review: getReader() used to bypass the limit.
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(json(new byte[500], false), new MockHttpServletResponse(), chain);

        HttpServletRequest passedOn = (HttpServletRequest) chain.getRequest();
        assertThatThrownBy(() -> passedOn.getReader().read(new char[1000]))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("larger than 100");
    }

    @Test
    void smallBodiesAndUploadsPassUntouched() throws Exception {
        MockFilterChain small = new MockFilterChain();
        filter.doFilter(json(new byte[50], true), new MockHttpServletResponse(), small);
        assertThat(((HttpServletRequest) small.getRequest()).getInputStream().readAllBytes()).hasSize(50);

        // Photo uploads have their own 5 MB multipart limit and are not touched here.
        MockHttpServletRequest upload = new MockHttpServletRequest("POST", "/api/scan/label");
        upload.setContentType("multipart/form-data; boundary=x");
        upload.setContent(new byte[5000]);
        MockFilterChain uploadChain = new MockFilterChain();
        filter.doFilter(upload, new MockHttpServletResponse(), uploadChain);
        assertThat(uploadChain.getRequest()).isSameAs(upload);
    }
}
