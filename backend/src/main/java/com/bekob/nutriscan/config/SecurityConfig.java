package com.bekob.nutriscan.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

/**
 * The protective filters for {@code /api/*}, in this order (lower runs first):
 * <ol>
 *   <li>{@link BodySizeLimitFilter}: oversized JSON bodies are rejected before anything reads them;</li>
 *   <li>{@link RateLimitFilter}: too many requests per minute -> 429, even before the key check,
 *       so floods without a key are cut off too;</li>
 *   <li>{@link AppKeyFilter}: wrong or missing key -> 401.</li>
 * </ol>
 * Registered here (not as {@code @Component}s) on purpose: {@code @WebMvcTest} slices load filter
 * components but not this configuration, so controller tests stay about controllers. Each filter
 * has its own tests.
 */
@Configuration
@EnableConfigurationProperties({AppKeyProperties.class, LimitsProperties.class})
public class SecurityConfig {

    static final String API = "/api/*";

    @Bean
    FilterRegistrationBean<BodySizeLimitFilter> bodySizeLimitFilter(LimitsProperties limits, JsonMapper jsonMapper) {
        return register(new BodySizeLimitFilter(limits.maxJsonBody().toBytes(), jsonMapper), 1);
    }

    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilter(LimitsProperties limits, Clock clock, JsonMapper jsonMapper) {
        return register(new RateLimitFilter(limits, clock, jsonMapper), 2);
    }

    @Bean
    FilterRegistrationBean<AppKeyFilter> appKeyFilter(AppKeyProperties props, JsonMapper jsonMapper) {
        return register(new AppKeyFilter(props.appKey(), jsonMapper), 3);
    }

    private static <F extends jakarta.servlet.Filter> FilterRegistrationBean<F> register(F filter, int order) {
        FilterRegistrationBean<F> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns(API);
        registration.setOrder(order);
        return registration;
    }
}
