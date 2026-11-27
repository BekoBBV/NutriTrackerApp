package com.bekob.nutriscan.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the {@link AppKeyFilter} for {@code /api/*}.
 *
 * <p>Registered here (not as a {@code @Component}) on purpose: {@code @WebMvcTest} slices load
 * filter components but not this configuration, so controller tests stay about controllers.
 * The filter has its own tests ({@code AppKeyFilterTest}).
 */
@Configuration
@EnableConfigurationProperties(AppKeyProperties.class)
public class SecurityConfig {

    @Bean
    FilterRegistrationBean<AppKeyFilter> appKeyFilter(AppKeyProperties props, JsonMapper jsonMapper) {
        FilterRegistrationBean<AppKeyFilter> registration =
                new FilterRegistrationBean<>(new AppKeyFilter(props.appKey(), jsonMapper));
        registration.addUrlPatterns("/api/*");
        return registration;
    }
}
