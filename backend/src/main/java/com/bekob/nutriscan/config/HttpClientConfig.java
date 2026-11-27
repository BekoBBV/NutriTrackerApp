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
 * from {@code spring.http.clients.*}); we add the Cloudflare base URL and token once here,
 * so no other class ever touches the token.
 */
@Configuration
@EnableConfigurationProperties(CloudflareProperties.class)
public class HttpClientConfig {

    @Bean
    RestClient cloudflareRestClient(RestClient.Builder builder, CloudflareProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiToken())
                .build();
    }
}
