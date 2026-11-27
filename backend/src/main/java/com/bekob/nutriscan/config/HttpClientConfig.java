package com.bekob.nutriscan.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

/**
 * HTTP clients for external APIs.
 *
 * <p>Spring Boot gives us a pre-configured {@link RestClient.Builder} (with the timeouts
 * from {@code spring.http.clients.*}); we add each API's base URL and key once here,
 * so no other class ever touches a key.
 */
@Configuration
@EnableConfigurationProperties({CloudflareProperties.class, UsdaProperties.class})
public class HttpClientConfig {

    @Bean
    RestClient cloudflareRestClient(RestClient.Builder builder, CloudflareProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiToken())
                .build();
    }

    /**
     * The USDA key goes in the X-Api-Key header (api.data.gov accepts it there), not in the
     * documented ?api_key= query parameter: URLs end up in error messages and logs, headers don't.
     */
    @Bean
    RestClient usdaRestClient(RestClient.Builder builder, UsdaProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader("X-Api-Key", props.apiKey())
                .build();
    }
}
